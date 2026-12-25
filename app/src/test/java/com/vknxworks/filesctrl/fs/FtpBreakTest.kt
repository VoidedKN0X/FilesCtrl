package com.vknxworks.filesctrl.fs

import com.vknxworks.filesctrl.data.NetServer
import com.vknxworks.filesctrl.data.Proto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** A small FTP server on this computer, with one file of 100000 bytes, whose transfers end early. */
class FtpBreakTest {
    private val home = InetAddress.getByName("127.0.0.1")
    private val server = ServerSocket(0, 50, home)
    @Volatile private var sendBytes = 100_000
    /** The answer after a transfer; empty: the connection just ends. */
    @Volatile private var after = "226 done"
    @Volatile private var listAnswer = "226 done"
    @Volatile private var content = ByteArray(100_000)
    @Volatile private var listed = "-rw-r--r-- 1 a a 100000 Jan 01 2026 one"

    init { thread(isDaemon = true) { try { while (true) server.accept().let { s -> thread(isDaemon = true) { try { s.use(::serve) } catch (_: IOException) {} } } } catch (_: IOException) {} } }
    @After fun stop() = server.close()

    private fun serve(s: Socket) {
        val i = s.getInputStream().bufferedReader(); val o = s.getOutputStream()
        fun say(t: String) { o.write("$t\r\n".toByteArray()); o.flush() }
        say("220 hello")
        var data: ServerSocket? = null
        while (true) {
            val l = i.readLine() ?: return
            when (l.substringBefore(' ').uppercase()) {
                "USER" -> say("331 password")
                "PASS" -> say("230 in")
                "PWD" -> say("257 \"/\"")
                "EPSV" -> { data = ServerSocket(0, 1, home); say("229 ok (|||${data.localPort}|)") }
                "PASV" -> { data = ServerSocket(0, 1, home); say("227 ok (127,0,0,1,${data.localPort / 256},${data.localPort % 256})") }
                "LIST" -> if (listAnswer.startsWith("226")) {
                    say("150 here"); data!!.accept().use { it.getOutputStream().write("$listed\r\n".toByteArray()) }; say(listAnswer)
                } else say(listAnswer)
                "RETR" -> { say("150 here"); data!!.accept().use { it.getOutputStream().write(content.copyOf(sendBytes)) }; if (after.isEmpty()) return; say(after) }
                "QUIT" -> { say("221 bye"); return }
                "SYST" -> say("215 UNIX Type: L8")
                "FEAT", "OPTS" -> say("500 no")
                else -> say("200 ok")
            }
        }
    }

    private fun vfs() = RemoteVfs.create(NetServer(type = Proto.FTP, host = "127.0.0.1", port = server.localPort, path = "/", username = "alice", password = "x", timeoutSec = 5))
    private fun read(v: RemoteVfs, offset: Long = 0) = v.openRead("/one", offset).use { it.readBytes().size }

    @Test fun transferThatEndsEarlyIsAnError() {
        val v = vfs()
        assertEquals(100_000, read(v))
        sendBytes = 40_000
        for (answer in listOf("426 broken", "451 broken", "")) {
            after = answer
            try { read(v); fail("$answer: half a file taken for the whole") } catch (_: IOException) {}
        }
        // The last word got lost, but everything had arrived.
        sendBytes = 100_000
        assertEquals(100_000, read(v))
        // Closing before the end is no error.
        v.openRead("/one").use { it.read() }
    }

    @Test fun vaultFileWithoutASize() {
        val f = VaultOnServer(vfs(), "/one")
        // Behind a link the size isn't known; then what is read decides.
        for (cut in listOf(f.whole.size, 0, 20, 80)) {
            content = f.whole.copyOf(cut); sendBytes = cut
            listed = "lrwxrwxrwx 1 a a 4 Jan 01 2026 one -> x"; f.check(cut == f.whole.size, sized = false)
            listed = "-rw-r--r-- 1 a a $cut Jan 01 2026 one"; f.check(cut == f.whole.size, sized = true)
        }
    }

    @Test fun failedListingDoesNotMeanTheFileIsGone() {
        val v = vfs()
        assertTrue(v.exists("/one")); assertTrue(!v.exists("/other")); assertEquals(100_000L, v.fileSize("/one"))
        listAnswer = "425 no connection"
        try { v.exists("/one"); fail("a failed listing counted as no") } catch (e: IOException) { assertTrue(e !is FileNotFoundException) }
        assertNull(v.fileSize("/"))
    }
}
