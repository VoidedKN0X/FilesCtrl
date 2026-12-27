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
    private class Bad(override val id: String, base: File) : Vfs by DirVfs(base) {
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
        val deleted = ArrayList<String>()
        private fun e(x: FileEntry) = x.copy(vfsId = id, isLink = x.path in links)
        override fun list(dir: String) = d.list(dir).map(::e)
        override fun stat(path: String) = if (statFails) throw IOException("no answer") else e(d.stat(path))
        override fun exists(path: String) = super<Vfs>.exists(path)
        override fun fileSize(path: String): Long? = if (noSizes) null else super<Vfs>.fileSize(path)
        override fun openRead(path: String): InputStream = d.openRead(path).let { s ->
            if (readOnly < 0) s else object : FilterInputStream(s) {
                var left = readOnly
                override fun read(b: ByteArray, off: Int, len: Int): Int =
                    if (left <= 0) -1 else super.read(b, off, minOf(left, len.toLong()).toInt()).also { if (it > 0) left -= it }
            }
        }
        override fun createFile(path: String) = if (readOnlyServer) throw IOException("read only") else d.createFile(path)
        override val isRemote = true
        override fun openWrite(path: String): OutputStream = if (readOnlyServer) throw IOException("read only") else object : FilterOutputStream(d.openWrite(path)) {
            var n = 0L
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (breakAt in 0..(n + len)) throw IOException("connection reset")
                val take = if (storeOnly < 0) len else (storeOnly - n).coerceIn(0, len.toLong()).toInt()
                out.write(b, off, take)
                n += len
            }
            override fun close() { super.close(); afterWrite(path); if (uploadAnswerLost) throw OutcomeUnknownException("no answer", IOException("reset")) }
        }
        /** Deleting "/one" is carried out here, the answer is lost, and "/one" itself still seems to be there. */
        var alsoGone: File? = null
        override fun delete(path: String, isDir: Boolean) {
            if (path == "/one") alsoGone?.let { it.delete(); throw IOException("no answer") }
            if (undeletable(path)) throw IOException("in use")
            if (failDeletes-- > 0) throw IOException("connection reset"); d.delete(path, isDir); deleted += path
        }
        override fun rename(from: String, to: String) {
            if (crossDevice) throw CrossDeviceException()
            if (from == renameFails) throw IOException("refused")
            d.rename(from, to)
            if (renameAnswerLost) throw IOException("no answer")
        }
    }

    private val warnings = ArrayList<String>()
    private val progress = object : Progress {
        override suspend fun step() {}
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
        b.afterWrite = { File(bDir, "f").delete() }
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
        assertTrue(File(aDir, "f").exists() && File(bDir, "f").exists())
        assertEquals(emptyList<String>(), b.deleted)
        assertEquals(1, warnings.size)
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
        b.afterWrite = { p -> if (p.endsWith("x")) put(aDir, "f/x", "changed!".toByteArray()) else put(aDir, "one", "changed!".toByteArray()) }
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
}
