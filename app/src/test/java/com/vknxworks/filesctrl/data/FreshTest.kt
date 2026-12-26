package com.vknxworks.filesctrl.data

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

/** Requests that go out once, against stand-in servers on this computer only. */
class FreshTest {
    private val taken = CopyOnWriteArrayList<String>()
    private val connections = AtomicInteger()
    private val open = CopyOnWriteArrayList<ServerSocket>()

    @After fun stop() = open.forEach { it.close() }

    /** A server that ends a connection after [idle] ms without a request, and never says so. */
    private fun server(idle: Int, tls: SSLContext? = null): String {
        val local = InetAddress.getByName("127.0.0.1")
        val listener = tls?.serverSocketFactory?.createServerSocket(0, 20, local) ?: ServerSocket(0, 20, local)
        open += listener
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val s = listener.accept()
                    connections.incrementAndGet()
                    thread(isDaemon = true) { runCatching { s.use { serve(it, idle) } } }
                }
            }
        }
        return "${if (tls == null) "http" else "https"}://127.0.0.1:${listener.localPort}"
    }

    private fun serve(s: Socket, idle: Int) {
        val input = s.getInputStream()
        while (true) {
            s.soTimeout = idle
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) return; head.append(b.toChar()) }
            var left = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
            while (left-- > 0) input.read()
            val what = head.substring(0, head.indexOf(" HTTP/"))
            taken += what
            if (what.endsWith("/hangup")) return
            val first = if (what.endsWith("/moved")) "307 Moved\r\nLocation: /elsewhere" else "200 OK"
            s.getOutputStream().apply { write("HTTP/1.1 $first\r\nContent-Length: 2\r\n\r\nok".toByteArray()); flush() }
        }
    }

    private fun OkHttpClient.read(url: String) = newCall(Request.Builder().url(url).build()).execute().use { it.code }
    private fun OkHttpClient.change(url: String, once: Once = Once("x".toRequestBody())) = newCall(Request.Builder().url(url).post(once).build()).execute().use { it.code }

    /** The server ended the kept connection: the change is answered, and came once. */
    @Test fun aChangeArrivesAfterTheServerEndedTheKeptConnection() {
        val url = server(idle = 500)
        val app = OkHttpClient()
        app.read("$url/page")
        Thread.sleep(2000)
        assertEquals(200, app.forChanges().change("$url/change"))
        assertEquals(listOf("GET /page", "POST /change"), taken)
    }

    /** The rule that must never break: the server took the change and gave no answer, so it isn't sent again. */
    @Test fun aChangeWithoutAnAnswerIsNeverSentAgain() {
        val url = server(idle = 5000)
        val app = OkHttpClient()
        for (client in listOf(app.forChanges(), app.forUploads())) {
            taken.clear()
            app.read("$url/page")
            client.change("$url/before")
            val once = Once("x".toRequestBody())
            assertTrue(runCatching { client.change("$url/hangup", once) }.exceptionOrNull() is IOException)
            assertTrue("it isn't known whether it was done", once.sent)
            Thread.sleep(500)
            assertEquals(listOf("GET /page", "POST /before", "POST /hangup"), taken)
        }
    }

    /** Files one after another share a connection; after two idle seconds the next one gets its own. */
    @Test fun uploadsShareAConnectionForTwoSeconds() {
        val url = server(idle = 3000)
        val uploads = OkHttpClient().forUploads()
        repeat(5) { uploads.change("$url/file") }
        assertEquals(1, connections.get())
        Thread.sleep(3500)
        assertEquals(200, uploads.change("$url/file"))
        assertEquals(2, connections.get())
        assertEquals(6, taken.size)
    }

    @Test fun theCopyIsMadeOnceAndKeepsTheRulesOfTheClient() {
        val app = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).readTimeout(7, TimeUnit.SECONDS)
            .addInterceptor(Interceptor { it.proceed(it.request()) }).addNetworkInterceptor(Interceptor { it.proceed(it.request()) }).build()
        for (copy in listOf(app.forChanges(), app.forUploads())) {
            assertNotSame(app.connectionPool, copy.connectionPool)
            assertSame(app.sslSocketFactory, copy.sslSocketFactory)
            assertSame(app.x509TrustManager, copy.x509TrustManager)
            assertSame(app.hostnameVerifier, copy.hostnameVerifier)
            assertSame(app.certificatePinner, copy.certificatePinner)
            assertSame(app.dns, copy.dns)
            assertSame(app.socketFactory, copy.socketFactory)
            assertSame(app.cookieJar, copy.cookieJar)
            assertSame(app.authenticator, copy.authenticator)
            assertSame(app.dispatcher, copy.dispatcher)
            assertEquals(app.interceptors, copy.interceptors)
            assertEquals(app.networkInterceptors, copy.networkInterceptors)
            assertEquals(listOf(false, false, 7000), listOf(copy.followRedirects, copy.followSslRedirects, copy.readTimeoutMillis))
        }
        val first = app.forChanges()
        assertSame(first, app.forChanges())
        assertNotSame(first, app.newBuilder().build().forChanges())
    }

    @Test fun aRefusedRequestAndARedirectStayWhatTheyWere() {
        val url = server(idle = 5000)
        val app = OkHttpClient.Builder().followRedirects(false)
            .addNetworkInterceptor(Interceptor { if (it.request().url.encodedPath == "/refused") throw IOException("refused by the app") else it.proceed(it.request()) }).build()
        for (client in listOf(app.forChanges(), app.forUploads())) {
            taken.clear()
            assertEquals(307, client.change("$url/moved"))
            assertEquals("refused by the app", runCatching { client.change("$url/refused") }.exceptionOrNull()?.message)
            assertEquals(listOf("POST /moved"), taken)
        }
    }

    /** A client that trusts one certificate only: nothing goes to a server with another. */
    @Test fun thePinHolds() {
        val good = certificate("good")
        val other = certificate("other")
        val pin = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) = throw CertificateException()
            override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) { if (chain[0] != good.second) throw CertificateException("not the pinned one") }
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }
        val app = OkHttpClient.Builder().sslSocketFactory(SSLContext.getInstance("TLS").apply { init(null, arrayOf(pin), null) }.socketFactory, pin).hostnameVerifier { _, _ -> true }.build()
        val right = server(5000, good.first)
        val wrong = server(5000, other.first)
        for (client in listOf(app.forChanges(), app.forUploads())) {
            taken.clear()
            assertEquals(200, client.change("$right/change"))
            assertTrue(runCatching { client.change("$wrong/change") }.exceptionOrNull() is IOException)
            assertEquals(listOf("POST /change"), taken)
        }
    }

    /** A made-up certificate, with the tool that comes with the JDK. */
    private fun certificate(name: String): Pair<SSLContext, X509Certificate> {
        val file = File.createTempFile(name, ".p12").apply { delete(); deleteOnExit() }
        val made = ProcessBuilder(File(System.getProperty("java.home"), "bin/keytool").path, "-genkeypair", "-alias", "a", "-keyalg", "EC", "-dname", "CN=$name",
            "-storetype", "PKCS12", "-storepass", "made-up", "-keystore", file.path).redirectErrorStream(true).start()
        val said = made.inputStream.bufferedReader().readText()
        assertEquals(said, 0, made.waitFor())
        val store = KeyStore.getInstance("PKCS12").apply { file.inputStream().use { load(it, "made-up".toCharArray()) } }
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, "made-up".toCharArray()) }
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) } to store.getCertificate("a") as X509Certificate
    }
}
