package com.vknxworks.filesctrl.fs

import com.vknxworks.filesctrl.data.NetServer
import com.vknxworks.filesctrl.data.Proto
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.random.Random

/** A small WebDAV server on this computer that ends the connection at the worst moment. */
class WebDavBreakTest {
    private val files: MutableMap<String, ByteArray> = ConcurrentHashMap()
    private val log = CopyOnWriteArrayList<String>()
    /** Ends the connection after this many bytes of the next upload. */
    @Volatile private var breakUploadAt = -1
    /** Carries out the next request with this method and ends the connection without an answer. */
    @Volatile private var loseAnswer = ""
    /** Only for a request with at least this many bytes. */
    @Volatile private var loseFrom = 0
    /** How many uploads of more than a megabyte came in. */
    @Volatile private var bigOnes = 0
    @Volatile private var givesSizes = true
    /** Answers every request with a sign-in page and "200 OK", without doing anything. */
    @Volatile private var page = false
    /** Answers only changes with that page; what is there can be looked at. */
    @Volatile private var pageForChanges = false
    /** Carries out changes, but answers with that page. */
    @Volatile private var doneWithPage = false
    /** Ends a connection after this many milliseconds without a request. */
    @Volatile private var idle = 0
    private val connections = java.util.concurrent.atomic.AtomicInteger()
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val data = ByteArray(3 * 1024 * 1024).also { Random(3).nextBytes(it) }

    init { thread(isDaemon = true) { try { while (true) server.accept().let { s -> thread(isDaemon = true) { try { s.use(::serve) } catch (_: IOException) {} } } } catch (_: IOException) {} } }
    @After fun stop() = server.close()

    private fun line(i: InputStream): String? {
        val b = ByteArrayOutputStream()
        while (true) { val c = i.read(); if (c < 0) return null; if (c == '\n'.code) return b.toString().trimEnd('\r'); b.write(c) }
    }

    private fun serve(s: Socket) {
        connections.incrementAndGet()
        s.soTimeout = idle
        val i = BufferedInputStream(s.getInputStream()); val o = s.getOutputStream()
        while (true) {
            val (method, path) = (line(i) ?: return).split(' ')
            val h = HashMap<String, String>()
            while (true) { val l = line(i) ?: return; if (l.isEmpty()) break; h[l.substringBefore(':').lowercase()] = l.substringAfter(':').trim() }
            log += method
            val body = ByteArrayOutputStream()
            val stop = if (method == "PUT" && breakUploadAt >= 0) breakUploadAt.also { breakUploadAt = -1 } else Int.MAX_VALUE
            if (h["transfer-encoding"] == "chunked") while (true) {
                val n = line(i)!!.toInt(16)
                body.write(i.readNBytes(n)); line(i)
                if (n == 0) break
                if (body.size() >= stop) return
            } else body.write(i.readNBytes(h["content-length"]?.toInt() ?: 0))
            val changes = method in setOf("PUT", "MKCOL", "DELETE", "MOVE")
            if (page || pageForChanges && changes) { val t = "<html>Sign in</html>"; o.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${t.length}\r\n\r\n$t".toByteArray()); o.flush(); continue }
            val p = path.trimEnd('/')
            var out = ""; var file: ByteArray? = null
            val code = when (method) {
                "GET" -> { file = files[p]; if (file == null) 404 else 200 }
                "PUT" -> { if (body.size() > 1_000_000) bigOnes++; files[p] = body.toByteArray(); 201 }
                "MKCOL" -> if (p in files) 405 else { files[p] = ByteArray(0); 201 }
                "DELETE" -> if (files.keys.removeAll { it == p || it.startsWith("$p/") }) 204 else 404
                "MOVE" -> if (p !in files) 404 else { files[h["destination"]!!.substringAfter("//").substringAfter('/').let { "/$it" }] = files.remove(p)!!; 201 }
                "PROPFIND" -> if (p !in files) 404 else {
                    val kids = if (h["depth"] == "1") files.keys.filter { it.startsWith("$p/") } else emptyList()
                    out = "<d:multistatus xmlns:d=\"DAV:\">" + (listOf(p) + kids).joinToString("") { "<d:response><d:href>$it</d:href><d:propstat><d:prop>${if (givesSizes) "<d:getcontentlength>${files[it]!!.size}</d:getcontentlength>" else ""}</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>" } + "</d:multistatus>"
                    207
                }
                else -> 405
            }
            if (doneWithPage && changes) { o.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 0\r\n\r\n".toByteArray()); o.flush(); continue }
            if (method == loseAnswer && body.size() >= loseFrom) { loseAnswer = ""; return }
            o.write("HTTP/1.1 $code X\r\nContent-Length: ${file?.size ?: out.length}\r\n\r\n$out".toByteArray()); file?.let(o::write); o.flush()
        }
    }

    /** "localhost" has two addresses, 127.0.0.1 and ::1: another one for OkHttp to try again with. */
    private fun vfs(host: String) = RemoteVfs.create(
        NetServer(type = Proto.WEBDAV, host = host, port = server.localPort, path = "/", username = "alice", password = "x", timeoutSec = 10, httpAcceptedHost = host),
    )

    private fun upload(v: Vfs, warm: Boolean): Boolean {
        files["/warm"] = ByteArray(0)
        if (warm) v.stat("/warm")
        breakUploadAt = 1_000_000
        return try { v.openWrite("/big").use { o -> data.toList().chunked(70_001).forEach { o.write(it.toByteArray()) } }; true } catch (_: IOException) { false }
    }

    @Test fun brokenUploadIsAnErrorAndIsNotSentAgain() {
        for (host in listOf("127.0.0.1", "localhost")) for (warm in listOf(false, true)) {
            files.clear(); log.clear()
            assertFalse("$host warm=$warm", upload(vfs(host), warm))
            assertEquals("$host warm=$warm", 1, log.count { it == "PUT" })
            assertFalse("$host warm=$warm: ${files["/big"]?.size}", "/big" in files)
        }
    }

    @Test fun wholeUploadArrivesWhole() {
        val v = vfs("127.0.0.1")
        v.openWrite("/big").use { it.write(data) }
        assertArrayEquals(data, files["/big"]); assertEquals(data.size.toLong(), v.fileSize("/big"))
        v.createFile("/none"); assertEquals(0L, v.fileSize("/none"))
    }

    @Test fun aServerThatEndsIdleConnectionsGetsEveryChangeOnce() {
        idle = 200
        val v = vfs("127.0.0.1")
        val steps = mapOf<String, () -> Unit>(
            "MKCOL" to { v.mkdir("/new") }, "MOVE" to { v.rename("/one", "/two") }, "DELETE" to { v.delete("/one", false) },
            "PUT" to { v.openWrite("/big").use { it.write(data) } },
        )
        for ((method, step) in steps) {
            files.clear(); files["/one"] = data; v.stat("/one"); log.clear()
            Thread.sleep(500)
            step()
            assertEquals(method, 1, log.count { it == method })
        }
        assertArrayEquals(data, files["/big"])
    }

    @Test fun filesAfterEachOtherShareAConnection() {
        val v = vfs("127.0.0.1")
        repeat(6) { n -> v.openWrite("/f$n").use { it.write(data, 0, 1000) } }
        // The first gets its own, like a single file.
        assertEquals(2, connections.get())
        repeat(6) { assertEquals(1000, files["/f$it"]?.size) }
    }

    @Test fun changeWithoutAnswerGoesOutOnce() {
        for (method in listOf("MKCOL", "MOVE", "DELETE", "PUT")) {
            files.clear(); files["/warm"] = ByteArray(0); files["/one"] = data
            val v = vfs("127.0.0.1"); v.stat("/warm"); log.clear(); loseAnswer = method
            val e = try {
                when (method) { "MKCOL" -> v.mkdir("/new"); "MOVE" -> v.rename("/one", "/two"); "DELETE" -> v.delete("/one", false); else -> v.createFile("/new") }
                null
            } catch (e: IOException) { e }
            assertTrue("$method: $e", e is OutcomeUnknownException)
            assertEquals(method, 1, log.count { it == method })
        }
    }

    @Test fun vaultFileWithoutASize() {
        val f = VaultOnServer(vfs("127.0.0.1"), "/one")
        for (cut in listOf(f.whole.size, 0, 20, 80)) for (sized in listOf(true, false)) {
            files["/one"] = f.whole.copyOf(cut); givesSizes = sized
            f.check(cut == f.whole.size, sized)
        }
    }

    @Test fun onlyAnEmptyFolderIsDeleted() {
        files["/f"] = ByteArray(0); files["/f/x"] = data
        val v = vfs("127.0.0.1")
        try { v.delete("/f", true); throw AssertionError("deleted a folder with a file in it") } catch (_: IOException) {}
        assertTrue("/f/x" in files)
        files.remove("/f/x"); v.delete("/f", true); assertFalse("/f" in files)
    }

    @Test fun aSignInPageIsNotDone() {
        val v = vfs("127.0.0.1"); files["/one"] = data
        for (what in listOf<() -> Unit>({ v.delete("/one", false) }, { v.rename("/one", "/two") }, { v.openWrite("/new").use { it.write(data) } })) {
            page = true
            // The look afterwards gets the page too, so nobody knows.
            val e = try { what(); null } catch (e: IOException) { e }
            page = false
            assertTrue("$e", e is OutcomeUnknownException)
            assertEquals(setOf("/one"), files.keys.toSet())
        }
    }

    @Test fun nothingWasChangedIsOnlySaidWhenItWasSeen() {
        val v = vfs("127.0.0.1"); files["/one"] = data; pageForChanges = true
        for (what in listOf<() -> Unit>({ v.delete("/one", false) }, { v.rename("/one", "/two") }, { v.mkdir("/new") }, { v.openWrite("/new").use { it.write(data) } })) {
            val e = try { what(); null } catch (e: IOException) { e }
            assertTrue("$e", e != null && e !is OutcomeUnknownException)
        }
    }

    /** The old file with the same name, also with the same size, is not the one that was sent. */
    @Test fun anOlderFileIsNoProofOfAnUpload() {
        val v = vfs("127.0.0.1"); pageForChanges = true
        for (old in listOf(data.copyOf(10), data.copyOf().also { it[5]++ })) for (sized in listOf(true, false)) {
            files["/one"] = old; givesSizes = sized
            val e = try { v.openWrite("/one").use { it.write(data) }; null } catch (e: IOException) { e }
            assertTrue("${old.size} $sized: $e", e != null)
        }
    }

    @Test fun aChangeThatWasDoneIsDoneWhateverThePageSays() {
        val v = vfs("127.0.0.1"); files["/one"] = data.copyOf(10); doneWithPage = true
        for (sized in listOf(true, false)) { givesSizes = sized; v.openWrite("/one").use { it.write(data) }; assertArrayEquals(data, files["/one"]) }
        v.rename("/one", "/two"); v.delete("/two", false)
        assertTrue(files.isEmpty())
    }

    /** A big file isn't read back, so whether it arrived isn't known: a move keeps the original, and the old file it would replace. */
    @Test fun movingABigFileKeepsTheOriginalWhenTheOutcomeIsNotKnown() {
        val dir = java.nio.file.Files.createTempDirectory("s").toFile()
        val big = ByteArray(9 * 1024 * 1024).also { Random(5).nextBytes(it) }; val old = data.copyOf(10)
        val from = object : Vfs by DirVfs(dir) { override val id = "net:from"; override fun stat(path: String) = DirVfs(dir).stat(path).copy(vfsId = id) }
        val to = vfs("127.0.0.1")
        val quiet = object : com.vknxworks.filesctrl.ops.Progress {
            override suspend fun step() {}
            override fun now(name: String) {}
            override fun bytes(n: Long) {}
            override fun file() {}
            override fun total(bytes: Long, files: Int) {}
            override fun warn(text: String) {}
        }
        for (lost in listOf(false, true)) for (replace in listOf(false, true)) {
            files.clear(); files["/d"] = ByteArray(0); if (replace) files["/d/one"] = old
            java.io.File(dir, "one").writeBytes(big); log.clear(); bigOnes = 0; loseFrom = 1_000_000
            if (lost) loseAnswer = "PUT" else doneWithPage = true
            val e = try {
                kotlinx.coroutines.runBlocking {
                    com.vknxworks.filesctrl.ops.Transfer({ if (it == from.id) from else to }, quiet).paste(
                        listOf(from.stat("/one")), Location(to.id, "/d"), true, com.vknxworks.filesctrl.ops.Conflict.Replace, com.vknxworks.filesctrl.ops.TransferState(), false,
                    )
                }
                null
            } catch (e: IOException) { e }
            doneWithPage = false
            val at = "lost=$lost replace=$replace: $e"
            assertTrue(at, e?.cause is OutcomeUnknownException)
            assertArrayEquals(at, big, java.io.File(dir, "one").readBytes())
            assertEquals(at, 1, bigOnes); assertEquals(at, 0, log.count { it == "GET" })
            // A new file that did arrive stays there, and that is what is said.
            assertArrayEquals(at, if (replace) old else big, files["/d/one"])
        }
        dir.deleteRecursively()
    }

    @Test fun lostConnectionInTheAppsOwnWords() {
        val v = vfs("127.0.0.1"); files["/one"] = data; v.stat("/one"); breakUploadAt = 1_000_000
        val e = try { v.openWrite("/big").use { o -> data.toList().chunked(70_001).forEach { o.write(it.toByteArray()) } }; null } catch (e: IOException) { e }
        assertFalse("$e", e == null || "http://" in e.message.orEmpty() || "stream" in e.message.orEmpty())
    }
}
