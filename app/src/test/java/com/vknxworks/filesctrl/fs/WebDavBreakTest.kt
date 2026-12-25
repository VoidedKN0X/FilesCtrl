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
    @Volatile private var givesSizes = true
    /** Answers every request with a sign-in page and "200 OK", without doing anything. */
    @Volatile private var page = false
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val data = ByteArray(3 * 1024 * 1024).also { Random(3).nextBytes(it) }

    init { thread(isDaemon = true) { try { while (true) server.accept().let { s -> thread(isDaemon = true) { try { s.use(::serve) } catch (_: IOException) {} } } } catch (_: IOException) {} } }
    @After fun stop() = server.close()

    private fun line(i: InputStream): String? {
        val b = ByteArrayOutputStream()
        while (true) { val c = i.read(); if (c < 0) return null; if (c == '\n'.code) return b.toString().trimEnd('\r'); b.write(c) }
    }

    private fun serve(s: Socket) {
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
            if (page) { val t = "<html>Sign in</html>"; o.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${t.length}\r\n\r\n$t".toByteArray()); o.flush(); continue }
            val p = path.trimEnd('/')
            var out = ""; var file: ByteArray? = null
            val code = when (method) {
                "GET" -> { file = files[p]; if (file == null) 404 else 200 }
                "PUT" -> { files[p] = body.toByteArray(); 201 }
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
            if (method == loseAnswer) { loseAnswer = ""; return }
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
            try { what(); throw AssertionError("taken for done") } catch (_: IOException) {}
            page = false
            assertEquals(setOf("/one"), files.keys.toSet())
        }
    }

    @Test fun lostConnectionInTheAppsOwnWords() {
        val v = vfs("127.0.0.1"); files["/one"] = data; v.stat("/one"); breakUploadAt = 1_000_000
        val e = try { v.openWrite("/big").use { o -> data.toList().chunked(70_001).forEach { o.write(it.toByteArray()) } }; null } catch (e: IOException) { e }
        assertFalse("$e", e == null || "http://" in e.message.orEmpty() || "stream" in e.message.orEmpty())
    }
}
