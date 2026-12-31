package com.vknxworks.filesctrl.ops

import com.vknxworks.filesctrl.fs.CrossDeviceException
import com.vknxworks.filesctrl.fs.DirVfs
import com.vknxworks.filesctrl.fs.FileEntry
import com.vknxworks.filesctrl.fs.Location
import com.vknxworks.filesctrl.fs.OutcomeUnknownException
import com.vknxworks.filesctrl.fs.Paths
import com.vknxworks.filesctrl.fs.Vfs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import kotlin.random.Random

/** Copying and moving between file systems that fail in every way a server can. A file must never be nowhere. */
class TransferTest {
    /** A folder on the PC that behaves like a server gone wrong. */
    private class Bad(override val id: String, private val base: File) : Vfs by DirVfs(base) {
        private val d = DirVfs(base)
        /** Stores this many bytes of a file and says it went well. */
        var storeOnly = -1L
        /** Reading ends after this many bytes, without an error. */
        var readOnly = -1L
        /** Writing fails after this many bytes. */
        var breakAt = -1L
        var noSizes = false
        var statFails = false
        var renameAnswerLost = false
        var uploadAnswerLost = false
        var renameFails: String? = null
        var crossDevice = false
        var readOnlyServer = false
        /** This many deletes fail before one works. */
        var failDeletes = 0
        var undeletable: (String) -> Boolean = { false }
        var links = emptySet<String>()
        var afterWrite: (String) -> Unit = {}
        /** Refuses to rename (also after this many that went well), and to read back what was uploaded. */
        var noRename = false
        var noReadBack = false
        /** Refuses names that begin with a dot: at once, or like WebDAV only at the end of an upload. */
        var refusesDots = false
        var late = false
        /** Can put a file over another in one step. */
        var oneStep = false
        var otherOwner = false
        private fun dot(path: String) { if (refusesDots && Paths.name(path).startsWith(".")) throw IOException("name refused: $path") }
        override val refusesLate get() = late
        override fun replace(from: String, to: String): Boolean = oneStep.also { if (it) Files.move(File(base, from).toPath(), File(base, to).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        /** Every path something was written to. */
        val wrote = ArrayList<String>()
        val deleted = ArrayList<String>()
        private fun e(x: FileEntry) = x.copy(vfsId = id, isLink = x.path in links)
        override fun list(dir: String) = d.list(dir).map(::e)
        override fun stat(path: String) = if (statFails) throw IOException("no answer") else e(d.stat(path)).let { if (otherOwner && Paths.name(path).startsWith(".filesctrl-part")) it.copy(uid = 7) else it }
        override fun exists(path: String) = super<Vfs>.exists(path)
        override fun fileSize(path: String): Long? = if (noSizes) null else super<Vfs>.fileSize(path)
        override fun openRead(path: String): InputStream = if (noReadBack) throw java.io.FileNotFoundException("write only") else d.openRead(path).let { s ->
            if (readOnly < 0) s else object : FilterInputStream(s) {
                var left = readOnly
                override fun read(b: ByteArray, off: Int, len: Int): Int =
                    if (left <= 0) -1 else super.read(b, off, minOf(left, len.toLong()).toInt()).also { if (it > 0) left -= it }
            }
        }
        override fun createFile(path: String) = dot(path).let { if (readOnlyServer) throw IOException("read only") else d.createFile(path) }
        override val isRemote = true
        override var connection = 0
        override fun openWrite(path: String): OutputStream = if (readOnlyServer) throw IOException("read only") else object : FilterOutputStream(if (late && refusesDots && Paths.name(path).startsWith(".")) java.io.ByteArrayOutputStream() else dot(path).let { d.openWrite(path) }) {
            var n = 0L
            init { wrote += path }
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (breakAt in 0..(n + len)) throw IOException("connection reset")
                val take = if (storeOnly < 0) len else (storeOnly - n).coerceIn(0, len.toLong()).toInt()
                out.write(b, off, take)
                n += len
            }
            override fun close() { super.close(); dot(path); afterWrite(path); if (uploadAnswerLost) throw OutcomeUnknownException("no answer", IOException("reset")) }
        }
        /** Deleting "/one" is carried out here, the answer is lost, and "/one" itself still seems to be there. */
        var alsoGone: File? = null
        override fun delete(path: String, isDir: Boolean) {
            if (path == "/one") alsoGone?.let { it.delete(); throw IOException("no answer") }
            if (undeletable(path)) throw IOException("in use")
            if (failDeletes-- > 0) throw IOException("connection reset"); d.delete(path, isDir); deleted += path
        }
        /** The renames that were told that nobody can have the name. */
        val free = ArrayList<String>()
        override fun renameFile(from: String, to: String, free: Boolean) { if (free) this.free += to; rename(from, to) }
        override fun rename(from: String, to: String) {
            if (crossDevice) throw CrossDeviceException()
            if (noRename || from == renameFails) throw IOException("refused")
            d.rename(from, to)
            if (renameAnswerLost) throw IOException("no answer")
        }
    }

    private val warnings = ArrayList<String>()
    private var pauseNow: () -> Boolean = { false }
    private var whilePaused: () -> Unit = {}
    private val progress = object : Progress {
        override var pauses = 0
        override suspend fun step() { if (pauseNow()) { pauseNow = { false }; pauses++; whilePaused() } }
        override fun now(name: String) {}
        override fun bytes(n: Long) {}
        override fun file() {}
        override fun total(bytes: Long, files: Int) {}
        override fun warn(text: String) { warnings += text }
    }
    private val aDir = Files.createTempDirectory("a").toFile()
    private val bDir = Files.createTempDirectory("b").toFile()
    private val a = Bad("net:a", aDir)
    private val b = Bad("net:b", bDir)
    private val all = HashMap<String, Vfs>().apply { put(a.id, a); put(b.id, b) }
    private val data = ByteArray(2_500_000).also { Random(1).nextBytes(it) }
    private val st = TransferState()

    private fun put(dir: File, path: String, bytes: ByteArray = data) = File(dir, path).also { it.parentFile!!.mkdirs(); it.writeBytes(bytes) }
    private fun transfer() = Transfer({ all.getValue(it) }, progress)
    private fun paste(vararg paths: String, move: Boolean = true, conflict: Conflict = Conflict.KeepBoth, from: Vfs = a, to: Location = Location(b.id, "/"), resume: Boolean = false) =
        runBlocking { transfer().paste(paths.map { from.stat(it) }, to, move, conflict, st, resume) }
    private fun failing(block: () -> Unit): Exception = try { block(); throw AssertionError("went through") } catch (e: IOException) { e }
    private fun leftovers(dir: File) = dir.walk().filter { it.name.startsWith(".filesctrl-") }.map { it.name }.toList()

    @Test fun ordinaryMoveAndCopy() {
        put(aDir, "f/x"); put(aDir, "f/sub/y", "y".toByteArray()); put(aDir, "f/empty", ByteArray(0)); put(aDir, "one")
        paste("/one", "/f", move = false)
        assertTrue(File(aDir, "one").exists() && File(aDir, "f/sub/y").exists())
        File(bDir, "f").deleteRecursively(); File(bDir, "one").delete(); st.arrived.clear(); st.folders.clear(); st.written.clear()
        paste("/one", "/f")
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertArrayEquals(data, File(bDir, "f/x").readBytes())
        assertEquals("y", File(bDir, "f/sub/y").readText()); assertEquals(0L, File(bDir, "f/empty").length())
        assertEquals(emptyList<String>(), aDir.list()!!.toList()); assertEquals(emptyList<String>(), warnings)
    }

    @Test fun fileStoredInPartKeepsTheSource() {
        put(aDir, "one"); b.storeOnly = 1000
        failing { paste("/one") }
        assertArrayEquals(data, File(aDir, "one").readBytes())
        assertFalse(File(bDir, "one").exists())
    }

    @Test fun folderWithOneFileStoredInPartKeepsTheSource() {
        put(aDir, "f/x"); put(aDir, "f/y"); b.storeOnly = 1000
        failing { paste("/f") }
        assertTrue(File(aDir, "f/x").length() == data.size.toLong() && File(aDir, "f/y").length() == data.size.toLong())
    }

    @Test fun copyStoredInPartIsAnError() {
        put(aDir, "one"); b.storeOnly = 1000
        failing { paste("/one", move = false) }
    }

    @Test fun readingThatEndsEarlyKeepsTheSource() {
        put(aDir, "one"); a.readOnly = 5000
        failing { paste("/one") }
        assertArrayEquals(data, File(aDir, "one").readBytes()); assertFalse(File(bDir, "one").exists())
    }

    @Test fun breakHalfwayKeepsTheSourceAndLeavesNothing() {
        put(aDir, "one"); b.breakAt = 1_500_000
        failing { paste("/one") }
        assertArrayEquals(data, File(aDir, "one").readBytes()); assertFalse(File(bDir, "one").exists())
    }

    @Test fun anUploadWithoutAnAnswerThatArrivedStays() {
        put(aDir, "f"); b.uploadAnswerLost = true
        for (move in listOf(true, false)) {
            assertFalse(failing { paste("/f", move = move) } is OutcomeUnknownException)
            assertTrue(File(aDir, "f").exists())
            assertArrayEquals(data, File(bDir, "f").readBytes())
            assertEquals(emptyList<String>(), b.deleted)
            File(bDir, "f").delete()
        }
        // An empty file that is there is there whole too.
        put(aDir, "empty", ByteArray(0))
        failing { paste("/empty") }
        assertTrue(File(aDir, "empty").exists() && File(bDir, "empty").exists())
        assertEquals(emptyList<String>(), warnings)
    }

    @Test fun anUploadWithoutAnAnswerThatDidNotArriveIsRemoved() {
        put(aDir, "f"); b.uploadAnswerLost = true; b.storeOnly = 1000
        failing { paste("/f") }
        assertTrue(File(aDir, "f").exists())
        assertFalse(File(bDir, "f").exists())
        // Reading the original ended early: what is there isn't the whole file.
        b.storeOnly = -1; a.readOnly = 1000
        failing { paste("/f") }
        assertFalse(File(bDir, "f").exists())
        a.readOnly = -1; b.storeOnly = 1000
        // Nothing of it there at all: nothing to delete, and nothing to say beside that.
        b.afterWrite = { File(bDir, it).delete() }
        val deletes = b.deleted.size
        failing { paste("/f") }
        assertEquals(deletes, b.deleted.size)
        assertFalse(File(bDir, "f").exists())
        assertEquals(emptyList<String>(), warnings)
        // It can't be removed: then it isn't called removed.
        b.afterWrite = {}; b.undeletable = { true }; b.storeOnly = 1000
        assertTrue(failing { paste("/f") } is OutcomeUnknownException)
        assertTrue(File(aDir, "f").exists())
        assertEquals(1, warnings.size)
    }

    @Test fun anUploadThatCannotBeLookedAtIsLeftAlone() {
        put(aDir, "f"); b.uploadAnswerLost = true; b.afterWrite = { b.statFails = true }
        assertTrue(failing { paste("/f") } is OutcomeUnknownException)
        assertTrue(File(aDir, "f").exists() && !File(bDir, "f").exists())
        val left = leftovers(bDir).single()
        assertEquals(emptyList<String>(), b.deleted)
        assertEquals(1, warnings.size); assertTrue(warnings.single(), left in warnings.single())
        // The next job in that folder takes it away.
        b.statFails = false; b.uploadAnswerLost = false; b.afterWrite = {}
        paste("/f")
        assertEquals(listOf("f"), bDir.list()!!.toList()); assertArrayEquals(data, File(bDir, "f").readBytes())
    }

    @Test fun replacingWithoutAnAnswerKeepsBothOldFiles() {
        put(aDir, "f"); put(bDir, "f", ByteArray(10)); b.uploadAnswerLost = true
        failing { paste("/f", conflict = Conflict.Replace) }
        assertArrayEquals(data, File(aDir, "f").readBytes())
        assertEquals(10L, File(bDir, "f").length())
        assertEquals(emptyList<String>(), leftovers(bDir))
    }

    @Test fun unknownSizeKeepsTheSourceAndSaysSo() {
        put(aDir, "one"); put(aDir, "f/x"); b.noSizes = true
        paste("/one", "/f")
        assertTrue(File(aDir, "one").exists() && File(aDir, "f/x").exists())
        assertArrayEquals(data, File(bDir, "one").readBytes())
        assertEquals(warnings.toString(), 2, warnings.size)
        warnings.clear(); File(bDir, "one").delete(); st.written.clear()
        paste("/one", move = false)
        assertEquals(1, warnings.size)
    }

    @Test fun onlyWhatArrivedLeavesTheFolder() {
        put(aDir, "f/x"); put(aDir, "f/link/inside"); a.links = setOf("/f/link")
        // Something new appears in the folder while it's being moved.
        b.afterWrite = { put(aDir, "f/new", "new".toByteArray()) }
        paste("/f")
        assertFalse(File(aDir, "f/x").exists())
        assertTrue(File(aDir, "f/link/inside").exists()); assertEquals("new", File(aDir, "f/new").readText())
        assertArrayEquals(data, File(bDir, "f/x").readBytes())
        assertEquals(warnings.toString(), 2, warnings.size)
    }

    @Test fun fileChangedMeanwhileStays() {
        put(aDir, "f/x"); put(aDir, "one")
        b.afterWrite = { p -> if (p.startsWith("/f/")) put(aDir, "f/x", "changed!".toByteArray()) else put(aDir, "one", "changed!".toByteArray()) }
        paste("/f", "/one")
        assertEquals("changed!", File(aDir, "f/x").readText()); assertEquals("changed!", File(aDir, "one").readText())
    }

    @Test fun retryDoesNotTrustNameAndSize() {
        // Another file with the same name and size is already there.
        val other = ByteArray(data.size); put(bDir, "one", other); put(aDir, "one")
        paste("/one", resume = true)
        assertArrayEquals(other, File(bDir, "one").readBytes())
        assertArrayEquals(data, File(bDir, "one (1)").readBytes())
    }

    @Test fun retryGoesOnWhereItStopped() {
        put(aDir, "f/1"); put(aDir, "f/2"); put(bDir, "f/old", "old".toByteArray())
        var n = 0
        val whole = { p: String -> File(bDir, p).length() == data.size.toLong() }
        b.afterWrite = { if (whole(it)) { n++; b.breakAt = 10 } }
        failing { paste("/f") }
        assertEquals(2, File(aDir, "f").list()!!.size)
        b.breakAt = -1; b.afterWrite = { if (whole(it)) n++ }
        paste("/f", resume = true)
        assertFalse(File(aDir, "f").exists())
        assertArrayEquals(data, File(bDir, "f (1)/1").readBytes()); assertArrayEquals(data, File(bDir, "f (1)/2").readBytes())
        assertEquals(listOf("old"), File(bDir, "f").list()!!.toList())
        assertEquals("the finished file isn't sent again", 2, n)
    }

    @Test fun failedQuestionIsNotANo() {
        put(aDir, "one"); put(bDir, "one", "there".toByteArray()); b.statFails = true
        failing { paste("/one") }
        assertEquals("there", File(bDir, "one").readText()); assertTrue(File(aDir, "one").exists())
    }

    @Test fun replaceKeepsTheOldFileUntilTheNewOneIsComplete() {
        put(aDir, "one"); put(bDir, "one", "old".toByteArray())
        for (broken in listOf<() -> Unit>({ b.breakAt = 1_500_000 }, { b.breakAt = -1; b.storeOnly = 1000 }, { b.storeOnly = -1; a.readOnly = 1000 })) {
            broken()
            failing { paste("/one", conflict = Conflict.Replace) }
            assertEquals("old", File(bDir, "one").readText()); assertTrue(File(aDir, "one").exists())
        }
        a.readOnly = -1; b.noSizes = true
        paste("/one", conflict = Conflict.Replace)
        assertEquals("old", File(bDir, "one").readText()); assertTrue(File(aDir, "one").exists())
        b.noSizes = false
        paste("/one", conflict = Conflict.Replace)
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertFalse(File(aDir, "one").exists())
        assertEquals(emptyList<String>(), leftovers(bDir))
    }

    @Test fun replaceInAMergedFolder() {
        put(aDir, "f/x"); put(bDir, "f/x", "old".toByteArray()); put(bDir, "f/other", "o".toByteArray())
        b.breakAt = 1_500_000
        failing { paste("/f", conflict = Conflict.Replace) }
        assertEquals("old", File(bDir, "f/x").readText())
        b.breakAt = -1
        paste("/f", conflict = Conflict.Replace, resume = true)
        assertArrayEquals(data, File(bDir, "f/x").readBytes()); assertEquals("o", File(bDir, "f/other").readText())
        assertFalse(File(aDir, "f").exists()); assertEquals(emptyList<String>(), leftovers(bDir))
    }

    @Test fun samePlaceReachedTwoWays() {
        put(aDir, "f/x"); put(aDir, "one")
        val again = Bad("net:again", aDir); all[again.id] = again
        for (c in Conflict.entries) paste("/one", "/f", conflict = c, to = Location(again.id, "/"))
        assertArrayEquals(data, File(aDir, "one").readBytes()); assertArrayEquals(data, File(aDir, "f/x").readBytes())
        paste("/one", move = false, conflict = Conflict.Replace, to = Location(again.id, "/"))
        assertArrayEquals(data, File(aDir, "one").readBytes()); assertArrayEquals(data, File(aDir, "one (1)").readBytes())
        assertEquals(emptyList<String>(), leftovers(aDir))
    }

    @Test fun theTestFileIsTakenAwayAlsoWhenTheConnectionBreaks() {
        put(aDir, "one"); val again = Bad("net:again", aDir); all[again.id] = again
        again.failDeletes = 2
        paste("/one", conflict = Conflict.Replace, to = Location(again.id, "/"))
        assertEquals(emptyList<String>(), leftovers(aDir)); assertTrue(File(aDir, "one").exists())
        again.failDeletes = 100; warnings.clear()
        paste("/one", conflict = Conflict.Replace, to = Location(again.id, "/"))
        assertTrue(warnings.toString(), warnings.any { ".filesctrl-" in it })
    }

    @Test fun readOnlyServers() {
        put(aDir, "one"); put(bDir, "one", "old".toByteArray())
        // Copying from one asks nothing of it.
        a.readOnlyServer = true
        paste("/one", move = false, conflict = Conflict.Replace); assertArrayEquals(data, File(bDir, "one").readBytes())
        st.arrived.clear(); st.written.clear()
        // Skipping what is there already is no error on one either.
        a.readOnlyServer = false; b.readOnlyServer = true
        paste("/one", conflict = Conflict.Skip); assertTrue(File(aDir, "one").exists())
        failing { paste("/one", conflict = Conflict.Replace) }; assertTrue(File(aDir, "one").exists() && File(bDir, "one").exists())
    }

    @Test fun notIntoItselfThroughASecondAddress() {
        put(aDir, "x/f/sub/deep/a")
        for ((base, path) in listOf("" to "/x/f/sub", "x" to "/f/sub/deep", "x/f" to "/sub", "x/f" to "/")) {
            val again = Bad("net:again", File(aDir, base)); all[again.id] = again
            for (move in listOf(true, false)) failing { paste("/x/f", move = move, to = Location(again.id, path)) }
        }
        assertEquals(1, aDir.walk().count { it.isFile })
        val again = Bad("net:again", aDir); all[again.id] = again
        paste("/x/f", move = false, to = Location(again.id, "/")); assertTrue(File(aDir, "f/sub/deep/a").exists())
    }

    @Test fun moveOnOneServerWithoutAnswerIsLookedUp() {
        put(aDir, "one"); File(aDir, "to").mkdir(); a.renameAnswerLost = true
        paste("/one", to = Location(a.id, "/to"))
        assertArrayEquals(data, File(aDir, "to/one").readBytes()); assertFalse(File(aDir, "one").exists())
    }

    @Test fun moveOnOneServerThatFailsPutsTheOldFileBack() {
        put(aDir, "one"); put(aDir, "to/one", "old".toByteArray()); a.renameFails = "/one"
        failing { paste("/one", to = Location(a.id, "/to"), conflict = Conflict.Replace) }
        assertEquals("old", File(aDir, "to/one").readText()); assertTrue(File(aDir, "one").exists())
        a.renameFails = null; a.crossDevice = false
        paste("/one", to = Location(a.id, "/to"), conflict = Conflict.Replace)
        assertArrayEquals(data, File(aDir, "to/one").readBytes()); assertFalse(File(aDir, "one").exists())
        assertEquals(emptyList<String>(), leftovers(aDir))
    }

    @Test fun twoFilesWithOneNameBothSurvive() {
        put(aDir, "p/one"); put(aDir, "q/one", "second".toByteArray())
        paste("/p/one", "/q/one", conflict = Conflict.Replace)
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertEquals("second", File(bDir, "one (1)").readText())
    }

    @Test fun syncKeepsTheOldFileUntilTheNewOneIsComplete() {
        put(aDir, "x"); put(bDir, "x", "old".toByteArray())
        val t = Transfer({ all.getValue(it) }, progress)
        b.storeOnly = 1000
        failing { runBlocking { t.syncFile(a, a.stat("/x"), b, "/x") } }
        assertEquals("old", File(bDir, "x").readText())
        b.storeOnly = -1; b.noSizes = true
        assertFalse(runBlocking { t.syncFile(a, a.stat("/x"), b, "/x") })
        assertEquals("old", File(bDir, "x").readText())
        b.noSizes = false
        assertTrue(runBlocking { t.syncFile(a, a.stat("/x"), b, "/x") })
        assertArrayEquals(data, File(bDir, "x").readBytes()); assertEquals(emptyList<String>(), leftovers(bDir))
        assertTrue(File(aDir, "x").exists())
    }

    @Test fun intoAVaultOnTheServer() {
        val ref = com.vknxworks.filesctrl.fs.ReferenceVault(File(bDir, "Vault")).apply { create(); addFile("one", "", "old".toByteArray()) }
        val v = com.vknxworks.filesctrl.fs.CryptoVfs("crypt:b", { b }, "/Vault").apply { unlock(ref.password.toCharArray()) }
        all[v.id] = v; put(aDir, "one"); put(aDir, "f/x"); put(aDir, "f/empty", ByteArray(0))
        val to = Location(v.id, "/")
        b.noSizes = true
        paste("/f", to = to); assertTrue(File(aDir, "f/x").exists())
        b.noSizes = false; b.breakAt = 1_500_000
        failing { paste("/one", to = to, conflict = Conflict.Replace) }
        assertEquals("old", v.openRead("/one").use { String(it.readBytes()) }); assertTrue(File(aDir, "one").exists())
        b.breakAt = -1; v.list("/f").forEach { v.delete(it.path, false) }; v.delete("/f", true); st.written.clear(); st.folders.clear()
        paste("/f", "/one", to = to, conflict = Conflict.Replace)
        assertArrayEquals(data, v.openRead("/one").use { it.readBytes() }); assertArrayEquals(data, v.openRead("/f/x").use { it.readBytes() })
        assertEquals(emptyList<String>(), aDir.list()!!.toList())
        assertEquals(setOf("one", "f"), v.list("/").map { it.name }.toSet())
    }

    @Test fun aCutOffVaultFileIsNotAnEmptyOne() {
        val ref = com.vknxworks.filesctrl.fs.ReferenceVault(File(aDir, "Vault")).apply { create(); addFile("one", "", "secret".toByteArray()); addFile("empty", "", ByteArray(0)) }
        val v = com.vknxworks.filesctrl.fs.CryptoVfs("crypt:a", { a }, "/Vault").apply { unlock(ref.password.toCharArray()) }
        all[v.id] = v
        val stored = File(ref.dirFor(""), ref.encName("one", "")); val whole = stored.readBytes()
        for (cut in listOf(0, 20, 67, 69, 80)) {
            stored.writeBytes(whole.copyOf(cut))
            assertEquals("$cut", -1L, v.stat("/one").size)
            failing { v.openRead("/one").use { it.readBytes() } }
            failing { runBlocking { transfer().paste(listOf(v.stat("/one")), Location(b.id, "/"), true, Conflict.Replace, st, false) } }
            assertTrue("$cut", stored.exists()); assertFalse("$cut", File(bDir, "one").exists())
        }
        // One whole part and a scrap of the next.
        val big = File(ref.dirFor(""), ref.encName("big", "")); ref.addFile("big", "", data)
        big.writeBytes(big.readBytes().copyOf(68 + 32768 + 28 + 10))
        assertEquals(-1L, v.stat("/big").size)
        failing { runBlocking { transfer().paste(listOf(v.stat("/big")), Location(b.id, "/"), true, Conflict.Replace, st, false) } }
        assertTrue(big.exists()); assertFalse(File(bDir, "big").exists()); big.delete()
        stored.writeBytes(whole)
        runBlocking { transfer().paste(listOf(v.stat("/one"), v.stat("/empty")), Location(b.id, "/"), true, Conflict.Replace, st, false) }
        assertEquals("secret", File(bDir, "one").readText()); assertEquals(0L, File(bDir, "empty").length()); assertFalse(stored.exists())
    }

    @Test fun theNewCopyStaysWhenItMayBeTheLastOne() {
        // The old file was the original itself, seen through another address, and the delete was carried out without an answer.
        put(aDir, "one"); put(bDir, "one", "old".toByteArray()); b.alsoGone = File(aDir, "one")
        failing { paste("/one", conflict = Conflict.Replace) }
        assertFalse(File(aDir, "one").exists())
        assertArrayEquals(data, File(bDir, leftovers(bDir).single()).readBytes())
        // The original is still there: then the new copy goes away again.
        b.alsoGone = File(aDir, "nothing"); File(bDir, leftovers(bDir).single()).delete(); put(aDir, "one")
        failing { paste("/one", conflict = Conflict.Replace) }
        assertArrayEquals(data, File(aDir, "one").readBytes()); assertEquals("old", File(bDir, "one").readText())
        assertEquals(emptyList<String>(), leftovers(bDir))
    }

    @Test fun tryingADeleteAgainWithoutAnAnswer() {
        put(aDir, "one"); put(aDir, "two")
        val items = listOf(a.stat("/one"), a.stat("/two")); File(aDir, "one").delete()
        a.statFails = true
        failing { runBlocking { transfer().deleteAll(items, true) {} } }
        assertTrue(File(aDir, "two").exists())
        a.statFails = false
        runBlocking { transfer().deleteAll(items, true) {} }
        assertFalse(File(aDir, "two").exists())
    }

    @Test fun anOldFileThatCannotBeDeletedIsNamed() {
        put(aDir, "one"); put(aDir, "f/one", "old".toByteArray()); a.undeletable = { ".filesctrl-" in it && File(aDir, it).readText() == "old" }
        paste("/one", conflict = Conflict.Replace, to = Location(a.id, "/f"))
        assertArrayEquals(data, File(aDir, "f/one").readBytes())
        val left = leftovers(aDir).single()
        assertEquals("old", File(aDir, "f/$left").readText())
        assertEquals("$warnings", 1, warnings.size)
    }

    @Test fun temporaryNamesFitAndTellThemselves() {
        val n = Transfer.tempName("x".repeat(255))
        assertTrue(n.toByteArray().size < 255 && n.startsWith(".filesctrl-") && Paths.isSafeName(n))
        if (Transfer.tempName("a") == Transfer.tempName("a")) fail("same name twice")
    }

    // ---------- New files under the name of a part ----------

    private fun isPart(path: String) = Parts.isOurs(Paths.name(path))

    @Test fun nothingHasItsNameBeforeItIsWhole() {
        put(aDir, "one"); put(aDir, "f/x"); put(aDir, "f/empty", ByteArray(0)); put(bDir, "two", "old".toByteArray()); put(aDir, "two")
        val seen = ArrayList<String>()
        b.afterWrite = { path -> if (listOf("one", "f/x", "f/empty").any { File(bDir, it).exists() && File(bDir, it).length() != File(aDir, it).length() }) seen += path }
        paste("/one", "/f", "/two", move = false, conflict = Conflict.Replace)
        assertEquals(4, b.wrote.size); assertTrue(b.wrote.toString(), b.wrote.all(::isPart)); assertEquals(emptyList<String>(), seen)
        assertEquals(setOf("one", "f", "two"), bDir.list()!!.toSet()); assertEquals(setOf("x", "empty"), File(bDir, "f").list()!!.toSet())
        assertArrayEquals(data, File(bDir, "two").readBytes())
    }

    @Test fun onlyOurOwnLeftoversGo() {
        val ours = Parts.take(); val busy = Parts.take()
        Parts.release(ours)
        val stay = listOf(busy, ours + ".txt", ours + " (1)", ours.uppercase(), ours.dropLast(1), ".filesctrl-part-00000000-0123abcd", Transfer.tempName("x"), ".filesctrl-part-1", "x")
        put(aDir, "f/x"); put(aDir, "f/sub/y")
        for (d in listOf("", "f/", "f/other/")) for (n in stay + ours) put(bDir, d + n, "s".toByteArray())
        val dir = Parts.take(); Parts.release(dir); put(bDir, "$dir/inside")
        val link = Parts.take(); Parts.release(link); put(bDir, link); b.links = setOf("/$link")
        paste("/f", move = false, conflict = Conflict.Replace)
        for (d in listOf("", "f/")) {
            for (n in stay) assertTrue(d + n, File(bDir, d + n).exists())
            assertFalse(d, File(bDir, d + ours).exists())
        }
        assertTrue("nothing goes into this folder", File(bDir, "f/other/$ours").exists())
        assertTrue(File(bDir, "$dir/inside").exists() && File(bDir, link).exists())
        Parts.release(busy)
    }

    @Test fun aNameTakenMeanwhileIsNotOverwritten() {
        for (move in listOf(false, true)) for (sub in listOf("", "f/")) {
            aDir.listFiles()!!.forEach { it.deleteRecursively() }; bDir.listFiles()!!.forEach { it.deleteRecursively() }
            st.arrived.clear(); st.written.clear(); st.folders.clear(); warnings.clear()
            put(aDir, sub + "one")
            b.afterWrite = { put(bDir, sub + "one", "stranger".toByteArray()) }
            paste(if (sub.isEmpty()) "/one" else "/f", move = move)
            assertEquals("stranger", File(bDir, sub + "one").readText()); assertArrayEquals(data, File(bDir, sub + "one (1)").readBytes())
            assertEquals(!move, File(aDir, sub + "one").exists()); assertEquals(1, warnings.size); assertEquals(emptyList<String>(), leftovers(bDir))
        }
    }

    @Test fun aNameTakenMeanwhileIsReplacedWhenThatWasChosen() {
        put(aDir, "one")
        b.afterWrite = { put(bDir, "one", "stranger".toByteArray()) }
        paste("/one", conflict = Conflict.Replace)
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertEquals(listOf("one"), bDir.list()!!.toList())
        // A folder that came there never goes for a file.
        st.arrived.clear(); st.written.clear(); File(bDir, "one").delete(); put(aDir, "one")
        b.afterWrite = { put(bDir, "one/inside") }
        paste("/one", conflict = Conflict.Replace)
        assertArrayEquals(data, File(bDir, "one/inside").readBytes()); assertArrayEquals(data, File(bDir, "one (1)").readBytes())
    }

    @Test fun aRetryLeavesWhatSomebodyElsePutInOurNewFolder() {
        put(aDir, "f/x"); b.breakAt = 10
        failing { paste("/f") }
        b.breakAt = -1; put(bDir, "f/x", "stranger".toByteArray())
        paste("/f", resume = true)
        assertEquals("stranger", File(bDir, "f/x").readText()); assertArrayEquals(data, File(bDir, "f/x (1)").readBytes())
        assertFalse(File(aDir, "f").exists())
    }

    @Test fun whereNothingCanBeRenamed() {
        put(aDir, "one"); put(aDir, "f/x"); put(aDir, "f/y"); b.noRename = true
        paste("/one", "/f")
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertArrayEquals(data, File(bDir, "f/x").readBytes()); assertArrayEquals(data, File(bDir, "f/y").readBytes())
        assertEquals(emptyList<String>(), leftovers(bDir)); assertEquals(emptyList<String>(), aDir.list()!!.toList()); assertEquals(emptyList<String>(), warnings)
        assertEquals("tried once per job", 1, b.wrote.count(::isPart))
        // Taken already, or half done: nothing of anybody else is written over, and nothing half stays.
        st.arrived.clear(); st.written.clear(); st.folders.clear(); put(aDir, "one"); put(aDir, "two")
        b.afterWrite = { if (it == "/one (1)") b.breakAt = 1_500_000 }
        failing { paste("/one", "/two") }
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertArrayEquals(data, File(bDir, "one (1)").readBytes())
        assertFalse(File(bDir, "two").exists()); assertTrue(File(aDir, "two").exists()); assertEquals(emptyList<String>(), leftovers(bDir))
    }

    @Test fun whereNothingCanBeRenamedNorReadBack() {
        put(aDir, "one"); b.noRename = true; b.noReadBack = true
        paste("/one")
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertFalse(File(aDir, "one").exists()); assertEquals(emptyList<String>(), leftovers(bDir))
    }

    @Test fun replacingWhereNothingCanBeRenamed() {
        put(aDir, "one"); put(bDir, "one", "old".toByteArray()); b.noRename = true
        paste("/one", conflict = Conflict.Replace)
        assertArrayEquals(data, File(bDir, "one").readBytes()); assertEquals(emptyList<String>(), leftovers(bDir)); assertFalse(File(aDir, "one").exists())
    }

    @Test fun onlyInAFolderThisJobMadeNobodyHasToLookForTheName() {
        put(aDir, "one"); put(aDir, "f/x"); put(aDir, "f/sub/y"); put(aDir, "g/z"); put(aDir, "g/new/w"); put(bDir, "g/there", "old".toByteArray())
        paste("/one", "/f", "/g", conflict = Conflict.Replace)
        assertEquals(setOf("/f/x", "/f/sub/y", "/g/new/w"), b.free.toSet())
        for (p in listOf("one", "f/x", "f/sub/y", "g/z", "g/new/w")) assertArrayEquals(p, data, File(bDir, p).readBytes())
        // A stranger's file that comes even there: the server refuses, and ours gets the next name.
        b.afterWrite = { if (it.startsWith("/h/")) { b.afterWrite = {}; put(bDir, "h/x", "stranger".toByteArray()) } }
        put(aDir, "h/x"); paste("/h")
        assertEquals("stranger", File(bDir, "h/x").readText()); assertArrayEquals(data, File(bDir, "h/x (1)").readBytes())
    }

    @Test fun afterAPauseOrANewConnectionTheNameIsLookedForAgain() {
        put(aDir, "f/1/x"); put(aDir, "f/2/x"); put(aDir, "f/3/x"); put(aDir, "f/3/y")
        // The first folder to get a file: paused right after its first file was begun, and somebody uses the pause.
        whilePaused = { b.wrote.single().let { put(bDir, Paths.parent(it) + "/x", "stranger".toByteArray()); put(bDir, Paths.parent(it) + "/y", "stranger".toByteArray()) } }
        pauseNow = { b.wrote.isNotEmpty() }
        paste("/f", move = false)
        val paused = Paths.parent(b.wrote.first())
        assertTrue(b.free.toString(), b.free.none { Paths.parent(it) == paused })
        assertEquals("stranger", File(bDir, "$paused/x").readText()); assertEquals("stranger", File(bDir, "$paused/y").readText())
        for (f in File(aDir, paused).list()!!) assertArrayEquals(data, File(bDir, "$paused/$f (1)").readBytes())
        // Folders made after the pause are known again.
        assertTrue(b.free.toString(), b.free.map(Paths::parent).toSet() == setOf("/f/1", "/f/2", "/f/3") - paused)
        // A new connection in the middle: the folder of before isn't trusted any more.
        b.free.clear(); b.wrote.clear(); put(aDir, "g/x"); put(aDir, "g/y")
        b.afterWrite = { if (b.wrote.size == 1) b.connection++ }
        paste("/g", move = false)
        assertEquals(emptyList<String>(), b.free); assertEquals(setOf("x", "y"), File(bDir, "g").list()!!.toSet())
    }

    @Test fun aRetryLooksForTheNamesInTheFolderOfBefore() {
        put(aDir, "f/x"); put(aDir, "f/y"); b.breakAt = 10
        failing { paste("/f") }
        b.breakAt = -1; put(bDir, "f/x", "stranger".toByteArray())
        paste("/f", resume = true)
        assertEquals(emptyList<String>(), b.free); assertEquals("stranger", File(bDir, "f/x").readText())
        for (n in listOf("x (1)", "y")) assertArrayEquals(data, File(bDir, "f/$n").readBytes())
    }

    /** Takes names in other letters for one, and writes over what is there on a rename that didn't look first, without a word. */
    private class OneName(private val base: File, private val d: DirVfs = DirVfs(base)) : Vfs by d {
        override val id = "net:one"
        override val isRemote = true
        val blind = ArrayList<String>()
        private fun key(n: String) = java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFC).lowercase()
        /** The path as it is there. */
        private fun there(path: String): String = path.split('/').filter { it.isNotEmpty() }.fold("") { at, n ->
            at + "/" + (File(base, at).list()?.firstOrNull { key(it) == key(n) } ?: n)
        }.ifEmpty { "/" }
        override fun list(dir: String) = d.list(there(dir)).map { it.copy(vfsId = id, path = Paths.join(dir, it.name)) }
        override fun stat(path: String) = d.stat(there(path)).copy(vfsId = id, path = path)
        override fun exists(path: String) = File(base, there(path)).exists()
        override fun fileSize(path: String): Long? = stat(path).size
        override fun openRead(path: String) = d.openRead(there(path))
        override fun openWrite(path: String) = d.openWrite(there(path))
        override fun mkdir(path: String) = d.mkdir(there(path))
        override fun createFile(path: String) = d.createFile(there(path))
        override fun delete(path: String, isDir: Boolean) = d.delete(there(path), isDir)
        override fun rename(from: String, to: String) { if (exists(to)) throw IOException("exists: $to"); over(from, to) }
        override fun renameFile(from: String, to: String, free: Boolean) { if (free) { blind += to; over(from, to) } else rename(from, to) }
        private fun over(from: String, to: String) { Files.move(File(base, there(from)).toPath(), File(base, there(to)).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
    }

    private val composed = "caf\u00e9.txt"
    private val apart = "cafe\u0301.txt"

    @Test fun namesThatAServerTakesForOneNeverCostAFile() {
        val names = listOf("Photo.txt", "photo.txt", "PHOTO.TXT", composed, apart, "CAF\u00c9.txt", "other.txt", "Sub/in.txt", "sub/in.txt", "sub/IN.txt", "Sub/only.txt")
        // All of one length: a file in the place of another one isn't noticed by its size.
        fun text(n: String) = "this is %02d".format(names.indexOf(n))
        for (move in listOf(false, true)) for (conflict in listOf(Conflict.KeepBoth, Conflict.Replace, Conflict.Skip)) {
            val from = Files.createTempDirectory("from").toFile(); val to = Files.createTempDirectory("to").toFile()
            val src = Bad("net:src", from); val dst = OneName(to)
            all[src.id] = src; all[dst.id] = dst
            for (n in names) put(from, "f/$n", text(n).toByteArray())
            runBlocking { transfer().paste(listOf(src.stat("/f")), Location(dst.id, "/"), move, conflict, TransferState(), false) }
            val arrived = to.walk().filter { it.isFile }.map { it.readText() }.toList()
            assertEquals("each at most once", arrived.size, arrived.toSet().size)
            for (n in names) {
                val whole = File(from, "f/$n").let { it.exists() && it.readText() == text(n) }
                assertTrue("$n move=$move $conflict $arrived", whole || move && text(n) in arrived)
            }
            assertTrue("the short way was taken: ${dst.blind}", dst.blind.isNotEmpty())
            assertEquals(dst.blind.size, dst.blind.map(TransferState::oneName).toSet().size)
            assertEquals(emptyList<String>(), leftovers(to))
        }
    }

    @Test fun namesTwiceInAnArchiveNeverCostAFile() {
        for (names in listOf(listOf("Photo.txt", "photo.txt", "other.txt"), listOf(composed, apart, "other.txt"), listOf("other.txt", "D/$apart", "d/$composed"))) {
            val to = Files.createTempDirectory("to").toFile(); val dst = OneName(to); all[dst.id] = dst
            val t = transfer()
            for (d in listOf("/u", "/u/d")) { dst.mkdir(d); t.madeFolder(dst, d) }
            t.madeFolder(dst, "/u/D")
            runBlocking {
                for (n in names) {
                    val part = t.beginUnpacked(dst, "/u/$n")
                    t.open(part).use { it.write("this is $n".toByteArray()) }
                    t.finish(part, null); part.release()
                }
            }
            assertEquals(names.map { "this is $it" }.toSet(), File(to, "u").walk().filter { it.isFile }.map { it.readText() }.toSet())
            // From the first refusal on it looks for every name.
            assertEquals(names.take(if (names[0] == "other.txt") 2 else 1).map { "/u/$it" }, dst.blind)
        }
    }

    @Test fun oneNameForWhatSomeStorageTakesForOne() {
        for ((x, y) in listOf("/a/Photo" to "/A/photo", "/$composed" to "/$apart", "/\u00c9" to "/e\u0301", "/x." to "/X", "/STRASSE" to "/stra\u00dfe", "/\u0130" to "/i\u0307"))
            assertEquals(x, TransferState.oneName(x), TransferState.oneName(y))
        assertFalse(TransferState.oneName("/a/b") == TransferState.oneName("/ab")); assertFalse(TransferState.oneName("/e") == TransferState.oneName("/\u00e9"))
    }

    @Test fun savingWhatComesFromAnotherApp() {
        fun save(name: String = "s") = runBlocking { transfer().save(name, { data.inputStream() }, b, "/$name") }
        assertEquals("/s", save()); assertArrayEquals(data, File(bDir, "s").readBytes()); assertTrue(b.wrote.all(::isPart))
        b.afterWrite = { put(bDir, "t", "stranger".toByteArray()) }
        assertEquals("/t (1)", save("t")); assertEquals("stranger", File(bDir, "t").readText())
        b.afterWrite = {}; b.breakAt = 1_500_000
        failing { save("u") }
        b.breakAt = -1; b.storeOnly = 1000
        failing { save("u") }
        assertEquals(setOf("s", "t", "t (1)"), bDir.list()!!.toSet())
    }

    @Test fun anErrorNamesTheRealFile() {
        put(aDir, "one"); val v = object : Vfs by b { override fun openWrite(path: String): OutputStream = throw IOException("no: $path") }
        all[b.id] = v
        assertEquals("no: /one", failing { paste("/one") }.message)
    }

    @Test fun aPlaceThatRefusesNamesWithADot() {
        for (late in listOf(false, true)) {
            aDir.listFiles()!!.forEach { it.deleteRecursively() }; bDir.listFiles()!!.forEach { it.deleteRecursively() }
            st.arrived.clear(); st.written.clear(); st.folders.clear(); b.wrote.clear()
            put(aDir, "one"); put(aDir, "f/x"); put(aDir, "f/y"); b.refusesDots = true; b.late = late
            paste("/one", "/f")
            assertArrayEquals(data, File(bDir, "one").readBytes()); assertArrayEquals(data, File(bDir, "f/y").readBytes())
            assertEquals(setOf("one", "f"), bDir.list()!!.toSet()); assertEquals(emptyList<String>(), aDir.list()!!.toList()); assertEquals(emptyList<String>(), warnings)
            assertEquals("the rest goes straight", listOf("/one", "/f/x", "/f/y"), b.wrote.sortedBy { listOf("/one", "/f/x", "/f/y").indexOf(it) })
            // What is there is not written over.
            put(aDir, "one", "new".toByteArray()); st.arrived.clear(); st.written.clear()
            assertEquals("/one (1)", runBlocking { transfer().save("one", { "new".byteInputStream() }, b, "/one") })
            assertArrayEquals(data, File(bDir, "one").readBytes()); warnings.clear()
        }
    }

    @Test fun refusedAltogetherSaysSoForTheRealName() {
        put(aDir, "one"); b.readOnlyServer = true
        assertEquals("read only", failing { paste("/one") }.message)
        b.readOnlyServer = false
        // A broken connection is not a refusal: nothing goes straight then.
        val v = object : Vfs by b {
            override fun openWrite(path: String): OutputStream = throw IOException("reset").also { b.wrote += path }
            override fun exists(path: String) = if (isPart(path)) throw IOException("reset") else b.exists(path)
        }
        all[b.id] = v
        failing { paste("/one") }
        assertTrue(b.wrote.all(::isPart)); assertFalse(File(bDir, "one").exists())
    }

    private fun saveText(text: String = "new text") = runBlocking { transfer().saveOver(b, "/t", text.toByteArray()) }

    @Test fun aChangedTextTakesThePlaceOfTheOldOneWhenItIsWhole() {
        for (one in listOf(true, false)) {
            b.oneStep = one; put(bDir, "t", "old text".toByteArray()); b.wrote.clear()
            b.afterWrite = { assertEquals("old text", File(bDir, "t").readText()) }
            saveText(); b.afterWrite = {}
            assertEquals("new text", File(bDir, "t").readText()); assertEquals(listOf("t"), bDir.list()!!.toList()); assertTrue(b.wrote.all(::isPart))
            // Cut off, stored in part, no room: the old one is whole.
            for (bad in listOf<() -> Unit>({ b.breakAt = 5 }, { b.breakAt = -1; b.storeOnly = 3 })) {
                bad(); failing { saveText("a longer text") }
                assertEquals("new text", File(bDir, "t").readText()); assertEquals(listOf("t"), bDir.list()!!.toList())
            }
            b.storeOnly = -1; b.breakAt = -1
        }
        // An answer that got lost, and a server that tells no size: read back.
        b.uploadAnswerLost = true; b.noSizes = true; b.afterWrite = {}
        saveText("third"); assertEquals("third", File(bDir, "t").readText()); assertEquals(emptyList<String>(), warnings)
    }

    @Test fun aChangedTextWhereTheNewOneCannotStandBesideIt() {
        for (why in listOf<() -> Unit>({ b.refusesDots = true }, { b.late = true }, { b.refusesDots = false; b.late = false; b.noRename = true }, { b.noRename = false; b.otherOwner = true }, { b.otherOwner = false; b.links = setOf("/t") })) {
            why(); put(bDir, "t", "old text".toByteArray()); b.wrote.clear()
            saveText()
            assertEquals("new text", File(bDir, "t").readText()); assertEquals(listOf("t"), bDir.list()!!.toList()); assertEquals("/t", b.wrote.last())
        }
        b.links = emptySet(); b.renameFails = "/t"; put(bDir, "t", "old".toByteArray())
        saveText(); assertEquals("new text", File(bDir, "t").readText()); assertEquals(listOf("t"), bDir.list()!!.toList())
    }

    @Test fun aChangedTextInAVault() {
        val ref = com.vknxworks.filesctrl.fs.ReferenceVault(File(bDir, "Vault")).apply { create(); addFile("t", "", "old".toByteArray()) }
        val v = com.vknxworks.filesctrl.fs.CryptoVfs("crypt:b", { b }, "/Vault").apply { unlock(ref.password.toCharArray()) }
        for (one in listOf(true, false)) { b.oneStep = one; runBlocking { transfer().saveOver(v, "/t", "new $one".toByteArray()) }; assertEquals("new $one", v.openRead("/t").use { String(it.readBytes()) }); assertEquals(1, v.list("/").size) }
    }
}
