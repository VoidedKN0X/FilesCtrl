package com.vknxworks.filesctrl.fs

import com.vknxworks.filesctrl.data.NetServer
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.FileNotFoundException
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.time.Duration
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R

/**
 * FTP and FTPS (explicit TLS). An FTP connection can only do one transfer at a time, so browsing uses one
 * shared connection and every open file gets its own.
 */
class FtpVfs(override val server: NetServer) : RemoteVfs {
    override val id = RemoteVfs.idFor(server.id)
    override val title: String get() = server.title
    override val canChmod = false

    private val lock = Any()
    private var ctl: FTPClient? = null
    @Volatile private var mlsd: Boolean? = null
    /** The login folder, used as the starting point when no folder is set. */
    @Volatile private var home: String? = null

    override val connected: Boolean get() = ctl?.isConnected == true

    private fun newClient(): FTPClient {
        val s = server
        var pinTm: TlsPin.PinningTrustManager? = null
        val c: FTPClient = if (s.secure) FTPSClient(false).apply {
            if (s.insecureTls) {
                // Self-signed: accept the certificate the user confirmed (by SHA-256), for this host only.
                val tm = TlsPin.PinningTrustManager(s.certPin)
                pinTm = tm
                trustManager = tm
                hostnameVerifier = tm.hostnameVerifier(s.host.trim())
            } else {
                // System-trusted certificates only, and they must name this host.
                trustManager = TlsPin.systemTrustManager()
                isEndpointCheckingEnabled = true
                hostnameVerifier = javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier()
            }
        } else FTPClient()
        val t = s.timeoutSec.coerceIn(2, 120)
        c.connectTimeout = t * 1000
        c.setDefaultTimeout(t * 1000)
        c.controlEncoding = "UTF-8"
        c.autodetectUTF8 = true
        c.setDataTimeout(Duration.ofSeconds(t.toLong()))
        try {
            c.connect(s.host.trim(), s.effectivePort)
            if (!FTPReply.isPositiveCompletion(c.replyCode)) throw IOException(App.str(R.string.the_server_refused_the_connection, c.replyString.trim()))
            c.soTimeout = t * 1000
            val user = s.username.ifBlank { "anonymous" }
            val pass = if (s.username.isBlank() && s.password.isBlank()) "filesctrl@" else s.password
            if (!c.login(user, pass)) throw IOException(App.str(R.string.wrong_username_or_password))
            if (c is FTPSClient) { c.execPBSZ(0); c.execPROT("P") }
            c.setFileType(FTP.BINARY_FILE_TYPE)
            c.enterLocalPassiveMode()
            if (mlsd == null) mlsd = try { c.hasFeature("MLST") } catch (_: Exception) { false }
            if (home == null) home = try { c.printWorkingDirectory() } catch (_: Exception) { null } ?: "/"
            return c
        } catch (e: Exception) {
            try { if (c.isConnected) c.disconnect() } catch (_: Exception) {}
            pinTm?.explain()?.let { throw it }
            throw friendly(e, App.str(R.string.connecting))
        }
    }

    private fun quit(c: FTPClient) {
        try { c.logout() } catch (_: Exception) {}
        try { if (c.isConnected) c.disconnect() } catch (_: Exception) {}
    }

    override fun close() = synchronized(lock) { ctl?.let { quit(it) }; ctl = null }

    /** Runs [block] on the shared control connection, reconnecting once if it dropped. */
    private fun <T> call(what: String, path: String, block: (FTPClient) -> T): T = synchronized(lock) {
        val c = ctl?.takeIf { it.isConnected } ?: newClient().also { ctl = it }
        try {
            return block(c)
        } catch (e: FileNotFoundException) {
            throw e
        } catch (e: FtpReplyException) {
            throw e
        } catch (e: Exception) {
            TlsPin.identityError(e)?.let { throw it }
            quit(c); ctl = null
            val c2 = newClient().also { ctl = it }
            return try { block(c2) } catch (e2: Exception) { throw friendly(e2, what, path) }
        }
    }

    private fun remote(path: String): String {
        // A line break would end the FTP command and start another one on the server.
        if (path.any { it == '\r' || it == '\n' }) throw IOException(App.str(R.string.invalid_character))
        return RemoteVfs.join(server.path.ifBlank { home ?: "/" }, path)
    }

    private fun entry(path: String, f: FTPFile): FileEntry {
        var mode = 0
        if (f.hasPermission(FTPFile.USER_ACCESS, FTPFile.READ_PERMISSION) || f.hasPermission(FTPFile.USER_ACCESS, FTPFile.WRITE_PERMISSION)) {
            var bits = 0
            val who = intArrayOf(FTPFile.USER_ACCESS, FTPFile.GROUP_ACCESS, FTPFile.WORLD_ACCESS)
            for ((i, w) in who.withIndex()) {
                if (f.hasPermission(w, FTPFile.READ_PERMISSION)) bits = bits or (4 shl (6 - 3 * i))
                if (f.hasPermission(w, FTPFile.WRITE_PERMISSION)) bits = bits or (2 shl (6 - 3 * i))
                if (f.hasPermission(w, FTPFile.EXECUTE_PERMISSION)) bits = bits or (1 shl (6 - 3 * i))
            }
            mode = (if (f.isDirectory) 0x4000 else if (f.isSymbolicLink) 0xA000 else 0x8000) or bits
        }
        return FileEntry(
            vfsId = id, path = path, name = f.name,
            isDir = f.isDirectory,
            size = if (f.isDirectory) 0 else f.size.coerceAtLeast(0),
            modified = f.timestamp?.timeInMillis ?: 0,
            mode = mode,
            isLink = f.isSymbolicLink,
        )
    }

    override fun list(dir: String): List<FileEntry> = call(App.str(R.string.listing), dir) { c ->
        val r = remote(dir)
        val files = if (mlsd == true) c.mlistDir(r) else c.listFiles(r)
        if (files == null || (files.isEmpty() && !FTPReply.isPositiveCompletion(c.replyCode))) {
            if (c.replyCode == 550) throw FileNotFoundException(App.str(R.string.not_found, dir))
            throw FtpReplyException(App.str(R.string.listing_failed, c.replyString.trim()))
        }
        // Some servers send full paths as names; keep the last part. Then drop "." / ".." and anything with NUL,
        // so a hostile server can't make a copy escape the destination folder.
        files.filterNotNull().onEach { it.name = it.name.orEmpty().substringAfterLast('/') }
            .filter { Paths.isSafeName(it.name) }
            .map { entry(Paths.join(dir, it.name), it) }
    }

    override fun stat(path: String): FileEntry = look(path)?.let { entry(path, it) } ?: FileEntry(id, path, Paths.name(path), true, 0, 0)

    /** What the server says about [path]; null for its top folder. */
    private fun look(path: String): FTPFile? {
        return call(App.str(R.string.reading), path) { c ->
            val r = remote(path)
            if (r == "/" || path == "/") return@call null
            val f = if (mlsd == true) c.mlistFile(r) else null
            if (f != null) return@call f.also { it.name = Paths.name(path) }
            // No MLST: look the name up in its folder.
            val parent = Paths.parent(r)
            val name = Paths.name(r)
            val list = c.listFiles(parent) ?: emptyArray()
            // A listing that failed doesn't mean the file isn't there (550: the folder itself isn't).
            if (!FTPReply.isPositiveCompletion(c.replyCode) && c.replyCode != 550) throw FtpReplyException(App.str(R.string.listing_failed, c.replyString.trim()))
            val found = list.firstOrNull { it != null && it.name.substringAfterLast('/') == name }
                ?: throw FileNotFoundException(App.str(R.string.not_found, path))
            found
        }
    }

    override fun openRead(path: String): InputStream = openRead(path, 0)

    /** Not every server lists sizes, and that of a link can be the link's own. */
    override fun fileSize(path: String): Long? = look(path)?.let { if (it.isDirectory || it.isSymbolicLink || it.size < 0) null else it.size }

    override fun openRead(path: String, offset: Long): InputStream {
        val c = newClient()
        try {
            if (offset > 0) c.restartOffset = offset
            val s = c.retrieveFileStream(remote(path))
            if (s == null) {
                val code = c.replyCode
                val msg = c.replyString.trim()
                quit(c)
                if (code == 550) throw FileNotFoundException(App.str(R.string.not_found, path))
                throw IOException(App.str(R.string.opening_failed, msg))
            }
            return object : FilterInputStream(s) {
                private var count = 0L
                private var ended = false
                override fun read(): Int = super.read().also { if (it < 0) ended = true else count++ }
                override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it < 0) ended = true else count += it }
                override fun close() {
                    val ok = try { super.close(); c.completePendingCommand() } catch (_: Exception) { false } finally { quit(c) }
                    // A broken transfer looks like the end of the file; only the server's last word tells them apart.
                    // When that word got lost, the size does.
                    if (ended && !ok) {
                        val size = try { fileSize(path) } catch (_: Exception) { null }
                        if (size != offset + count) throw IOException(App.str(R.string.read_ended_early, Paths.name(path)))
                    }
                }
            }
        } catch (e: IOException) {
            quit(c); throw e
        }
    }

    override fun openWrite(path: String): OutputStream {
        if (server.readOnly) throw IOException(App.str(R.string.the_share_is_read_only))
        val c = newClient()
        val s = c.storeFileStream(remote(path)) ?: run {
            val msg = c.replyString.trim()
            quit(c)
            throw IOException(App.str(R.string.creating_failed, Paths.name(path), msg))
        }
        return object : FilterOutputStream(s) {
            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            override fun close() {
                try {
                    super.close()
                    // The server confirms the upload only after the data connection closes.
                    if (!c.completePendingCommand()) throw IOException(App.str(R.string.saving_failed, Paths.name(path), c.replyString.trim()))
                } finally { quit(c) }
            }
        }
    }

    private fun check(c: FTPClient, ok: Boolean, what: String, path: String) {
        if (ok) return
        val msg = c.replyString.trim()
        if (c.replyCode == 550 && what != App.str(R.string.creating_folder)) {
            // 550 is also the server's "permission denied" and "directory not empty": only what really isn't there
            // any more is "not found"; everything else keeps the server's own words.
            val there = try { stat(path); true } catch (_: FileNotFoundException) { false } catch (_: Exception) { true }
            if (!there) throw FileNotFoundException(App.str(R.string.not_found, path))
        }
        throw FtpReplyException(App.str(R.string.failed, what, Paths.name(path), msg))
    }

    override fun mkdir(path: String) = call(App.str(R.string.creating_folder), path) { c ->
        check(c, c.makeDirectory(remote(path)), App.str(R.string.creating_folder), path)
    }

    override fun createFile(path: String) {
        if (exists(path)) throw IOException(App.str(R.string.already_exists, Paths.name(path)))
        openWrite(path).close()
    }

    override fun delete(path: String, isDir: Boolean) = call(App.str(R.string.deleting), path) { c ->
        check(c, if (isDir) c.removeDirectory(remote(path)) else c.deleteFile(remote(path)), App.str(R.string.deleting), path)
    }

    override fun rename(from: String, to: String) {
        if (from != to && exists(to)) throw IOException(App.str(R.string.already_exists, Paths.name(to)))
        renameFile(from, to, free = true)
    }

    override fun renameFile(from: String, to: String, free: Boolean) {
        if (!free) return rename(from, to)
        call(App.str(R.string.renaming), from) { c -> check(c, c.rename(remote(from), remote(to)), App.str(R.string.renaming), from) }
    }

    override fun setModified(path: String, time: Long) {
        try {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            call(App.str(R.string.setting_time), path) { c -> c.setModificationTime(remote(path), fmt.format(Date(time))) }
        } catch (_: Exception) {}
    }

    override fun space(path: String): Space? = null

    private fun friendly(e: Exception, what: String, path: String? = null): IOException = TlsPin.identityError(e) ?: when (e) {
        is FileNotFoundException -> e
        is javax.net.ssl.SSLException -> IOException(
            if (server.insecureTls) App.str(R.string.failed_tls_error, what, e.message)
            else App.str(R.string.failed_the_server_s_certificate_isn, what, server.host),
        )
        is java.net.SocketTimeoutException -> IOException(App.str(R.string.failed_the_server_stopped_responding, what))
        is java.net.ConnectException -> IOException(App.str(R.string.couldn_t_reach_on_port_is_the_ftp, server.host, server.effectivePort))
        is java.net.UnknownHostException -> IOException(App.str(R.string.unknown_server_address, server.host))
        is IOException -> if (e.message.isNullOrBlank()) IOException(App.str(R.string.failed_2, what)) else e
        else -> IOException(App.str(R.string.failed_3, what, e.message ?: e.javaClass.simpleName))
    }
}

/** A clear "no" from the FTP server; not worth reconnecting for. */
class FtpReplyException(message: String) : IOException(message)
