package com.vknxworks.filesctrl.fs

import android.system.OsConstants
import com.vknxworks.filesctrl.data.NetServer
import com.vknxworks.filesctrl.nfs.NfsException
import com.vknxworks.filesctrl.nfs.NfsNative
import com.vknxworks.filesctrl.nfs.NfsSession
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R

/** A saved NFS share. Paths are absolute inside the export ("/" is the export itself). */
class NfsVfs(override val server: NetServer) : RemoteVfs {
    val session = NfsSession(server)
    override val id = RemoteVfs.idFor(server.id)
    override val title: String get() = server.title
    override val canChmod = true
    override val connected: Boolean get() = session.isConnected

    private fun fromStat(path: String, name: String, st: LongArray, at: Int = 0, linkType: Boolean = false): FileEntry {
        // Some servers put extra bits above the file type; keep type + permissions only.
        val mode = (st[at + NfsNative.ST_MODE] and 0xFFFF).toInt()
        return FileEntry(
            vfsId = id, path = path, name = name,
            isDir = (mode and 0xF000) == 0x4000,
            size = st[at + NfsNative.ST_SIZE],
            modified = st[at + NfsNative.ST_MTIME],
            mode = mode,
            uid = st[at + NfsNative.ST_UID].toInt(),
            gid = st[at + NfsNative.ST_GID].toInt(),
            isLink = linkType || (mode and 0xF000) == 0xA000,
        )
    }

    override fun list(dir: String): List<FileEntry> = session.callRetry { h ->
        val res = NfsNative.list(h, dir) ?: session.fail(h, App.str(R.string.listing), dir)
        @Suppress("UNCHECKED_CAST")
        val names = res[0] as Array<String>
        val rows = res[1] as LongArray
        val count = (res[2] as IntArray)[0]
        val per = NfsNative.LIST_FIELDS
        val st = LongArray(NfsNative.STAT_FIELDS)
        (0 until count).filter { Paths.isSafeName(names[it]) }.map { i ->
            val name = names[i]
            val path = Paths.join(dir, name)
            val isLink = rows[i * per + NfsNative.STAT_FIELDS] == NfsNative.TYPE_SYMLINK ||
                ((rows[i * per + NfsNative.ST_MODE] and 0xF000) == 0xA000L)
            if (isLink && NfsNative.stat(h, path, true, st) == 0) {
                // Show a link as what it points to (folder or file), marked as a link.
                fromStat(path, name, st, linkType = true)
            } else fromStat(path, name, rows, i * per, isLink)
        }
    }

    override fun stat(path: String): FileEntry = session.callRetry { h ->
        val st = LongArray(NfsNative.STAT_FIELDS)
        session.ok(h, NfsNative.stat(h, path, true, st), App.str(R.string.reading), path)
        val e = fromStat(path, Paths.name(path), st)
        if (path != "/") {
            val lst = LongArray(NfsNative.STAT_FIELDS)
            if (NfsNative.stat(h, path, false, lst) == 0 && (lst[0] and 0xF000) == 0xA000L) return@callRetry e.copy(isLink = true)
        }
        e
    }

    override fun openRead(path: String): InputStream = NfsInputStream(session, path)
    override fun openWrite(path: String): OutputStream = NfsOutputStream(session, path)

    override fun mkdir(path: String) = session.callRetry { h ->
        session.ok(h, NfsNative.mkdir(h, path), App.str(R.string.creating_folder), Paths.name(path)); Unit
    }

    override fun createFile(path: String) = session.callRetry { h ->
        if (NfsNative.stat(h, path, false, LongArray(NfsNative.STAT_FIELDS)) == 0)
            throw NfsException(OsConstants.EEXIST, App.str(R.string.already_exists, Paths.name(path)))
        val fh = NfsNative.creat(h, path, 0b110_100_100)
        if (fh == 0L) session.fail(h, App.str(R.string.creating_file), Paths.name(path))
        NfsNative.close(h, fh); Unit
    }

    override fun delete(path: String, isDir: Boolean) = session.callRetry { h ->
        val rc = if (isDir) NfsNative.rmdir(h, path) else NfsNative.unlink(h, path)
        session.ok(h, rc, App.str(R.string.deleting), Paths.name(path)); Unit
    }

    override fun rename(from: String, to: String) = session.callRetry { h ->
        if (from != to) {
            // NFS is case-sensitive: "a" -> "A" must not overwrite a different existing "A".
            val toSt = LongArray(NfsNative.STAT_FIELDS)
            if (NfsNative.stat(h, to, false, toSt) == 0) {
                val fromSt = LongArray(NfsNative.STAT_FIELDS)
                val same = NfsNative.stat(h, from, false, fromSt) == 0 && fromSt[NfsNative.ST_INO] == toSt[NfsNative.ST_INO]
                if (!same) throw NfsException(OsConstants.EEXIST, App.str(R.string.already_exists, Paths.name(to)))
            }
        }
        session.ok(h, NfsNative.rename(h, from, to), App.str(R.string.renaming), Paths.name(from)); Unit
    }

    override fun replace(from: String, to: String): Boolean = session.callRetry { h -> NfsNative.rename(h, from, to) == 0 }

    override fun setModified(path: String, time: Long) {
        try { session.call { h -> NfsNative.utimes(h, path, time, time) } } catch (_: IOException) {}
    }

    override fun chmod(path: String, mode: Int) = session.callRetry { h ->
        session.ok(h, NfsNative.chmod(h, path, mode and 0xFFF), App.str(R.string.changing_permissions), Paths.name(path)); Unit
    }

    fun chown(path: String, uid: Int, gid: Int) = session.callRetry { h ->
        session.ok(h, NfsNative.chown(h, path, uid, gid), App.str(R.string.changing_owner), Paths.name(path)); Unit
    }

    fun symlink(target: String, link: String) = session.callRetry { h ->
        session.ok(h, NfsNative.symlink(h, target, link), App.str(R.string.creating_link), Paths.name(link)); Unit
    }

    override fun readlink(path: String): String? = session.callRetry { h -> NfsNative.readlink(h, path) }

    override fun space(path: String): Space? = try {
        session.callRetry { h ->
            val out = LongArray(4)
            if (NfsNative.statvfs(h, path, out) != 0 || out[0] <= 0) null
            else Space(out[0] * out[1], out[0] * out[3])
        }
    } catch (_: IOException) { null }

    override fun close() = session.close()

    // close() retires the session for good; dropping just disconnects so the next call reconnects.
    override fun drop() = session.disconnect()

    override fun openRandom(path: String, write: Boolean, truncate: Boolean): RandomFile =
        NfsRandomFile(session, path, write, truncate)
}

private const val CHUNK = 1024 * 1024

/** Reads a file sequentially; reopens it transparently if the connection was re-established. */
class NfsInputStream(private val session: NfsSession, private val path: String) : InputStream() {
    private var fh = 0L
    private var gen = -1
    private var pos = 0L
    private var closed = false
    private val one = ByteArray(1)

    init {
        // Open now, so a missing or unreadable source fails before anything is written anywhere.
        session.callRetry { h -> handle(h) }
    }

    private fun handle(h: Long): Long {
        if (fh == 0L || gen != session.generation) {
            fh = NfsNative.open(h, path, NfsNative.O_READ, 0)
            if (fh == 0L) session.fail(h, App.str(R.string.opening), Paths.name(path))
            gen = session.generation
        }
        return fh
    }

    override fun read(): Int = if (read(one, 0, 1) <= 0) -1 else one[0].toInt() and 0xFF

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (closed) throw IOException(App.str(R.string.stream_closed))
        if (len == 0) return 0
        val n = session.callRetry { h ->
            val f = handle(h)
            session.ok(h, NfsNative.pread(h, f, pos, b, off, minOf(len, CHUNK)), App.str(R.string.reading), Paths.name(path))
        }
        if (n <= 0) return -1
        pos += n
        return n
    }

    override fun skip(n: Long): Long {
        if (n <= 0) return 0
        pos += n
        return n
    }

    override fun close() {
        if (closed) return
        closed = true
        if (fh != 0L) session.callIfConnected { h -> if (gen == session.generation) NfsNative.close(h, fh) }
        fh = 0L
    }
}

/** Creates/truncates a file and writes it sequentially, batching small writes into 1 MiB requests. */
class NfsOutputStream(private val session: NfsSession, private val path: String) : OutputStream() {
    private var fh = 0L
    private var gen = -1
    private var pos = 0L
    private val buf = ByteArray(CHUNK)
    private var used = 0
    private var closed = false

    init {
        session.callRetry { h ->
            fh = NfsNative.open(h, path, NfsNative.O_WRITE or NfsNative.O_CREATE or NfsNative.O_TRUNC, 0b110_100_100)
            if (fh == 0L) session.fail(h, App.str(R.string.creating), Paths.name(path))
            gen = session.generation
        }
    }

    override fun write(b: Int) {
        if (used == buf.size) flushBuffer()
        buf[used++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        var o = off
        var left = len
        while (left > 0) {
            if (used == 0 && left >= buf.size) {
                // Big writes go straight through.
                writeOut(b, o, buf.size)
                o += buf.size; left -= buf.size
                continue
            }
            val n = minOf(left, buf.size - used)
            System.arraycopy(b, o, buf, used, n)
            used += n; o += n; left -= n
            if (used == buf.size) flushBuffer()
        }
    }

    private fun flushBuffer() {
        if (used > 0) writeOut(buf, 0, used)
        used = 0
    }

    private fun writeOut(b: ByteArray, off: Int, len: Int) {
        if (closed) throw IOException(App.str(R.string.stream_closed))
        session.call { h ->
            if (gen != session.generation) {
                // Reconnected: what was sent before may never have been stored (NFS 3 only promises that at the end), and
                // carrying on would leave a hole nobody notices. Only a file nothing was written to yet can go on.
                if (pos > 0) throw IOException(App.str(R.string.connection_lost_while_saving, Paths.name(path)))
                fh = NfsNative.open(h, path, NfsNative.O_WRITE, 0)
                if (fh == 0L) session.fail(h, App.str(R.string.writing), Paths.name(path))
                gen = session.generation
            }
            session.ok(h, NfsNative.pwrite(h, fh, pos, b, off, len), App.str(R.string.writing), Paths.name(path))
        }
        pos += len
    }

    override fun flush() = flushBuffer()

    override fun close() {
        if (closed) return
        try {
            flushBuffer()
        } finally {
            closed = true
            val f = fh
            fh = 0L
            if (f != 0L) {
                // On NFSv3 the close commits unstable writes: a failure here means the data isn't safely stored.
                session.call { h ->
                    if (gen != session.generation) throw IOException(App.str(R.string.connection_lost_while_saving, Paths.name(path)))
                    session.ok(h, NfsNative.close(h, f), App.str(R.string.saving), Paths.name(path))
                }
            }
        }
    }
}

/** Random access over one NFS file handle; reopens it if the connection was re-established. */
class NfsRandomFile(
    private val session: NfsSession,
    private val path: String,
    private val write: Boolean,
    truncate: Boolean,
) : RandomFile {
    private var fh = 0L
    private var gen = 0
    private var length = 0L
    /** Written but not yet confirmed as stored by the server. */
    @Volatile private var unsaved = false
    @Volatile private var closed = false
    private val closing = java.util.concurrent.atomic.AtomicBoolean(false)

    init {
        val flags = when {
            !write -> NfsNative.O_READ
            truncate -> NfsNative.O_RDWR or NfsNative.O_CREATE or NfsNative.O_TRUNC
            else -> NfsNative.O_RDWR or NfsNative.O_CREATE
        }
        session.callRetry { h ->
            fh = NfsNative.open(h, path, flags, 0b110_100_100)
            if (fh == 0L) session.fail(h, App.str(R.string.opening), Paths.name(path))
            gen = session.generation
            val st = LongArray(NfsNative.STAT_FIELDS)
            if (NfsNative.fstat(h, fh, st) == 0) length = st[NfsNative.ST_SIZE]
        }
    }

    private fun handle(h: Long): Long {
        if (closed) throw IOException(App.str(R.string.file_closed))
        if (gen != session.generation) {
            fh = NfsNative.open(h, path, if (write) NfsNative.O_RDWR else NfsNative.O_READ, 0)
            if (fh == 0L) session.fail(h, App.str(R.string.opening), Paths.name(path))
            gen = session.generation
        }
        return fh
    }

    override fun size() = length

    override fun read(offset: Long, buf: ByteArray, len: Int): Int = session.callRetry { h ->
        val f = handle(h)
        var done = 0
        while (done < len) {
            val n = NfsNative.pread(h, f, offset + done, buf, done, len - done)
            if (n < 0) session.ok(h, n, App.str(R.string.reading), Paths.name(path))
            if (n <= 0) break
            done += n
        }
        done
    }

    override fun write(offset: Long, buf: ByteArray, len: Int) {
        session.callRetry { h ->
            session.ok(h, NfsNative.pwrite(h, handle(h), offset, buf, 0, len), App.str(R.string.writing), Paths.name(path))
        }
        unsaved = true
        if (offset + len > length) length = offset + len
    }

    override fun sync() {
        session.call { h ->
            if (closed) throw IOException(App.str(R.string.file_closed))
            if (gen != session.generation) throw IOException(App.str(R.string.connection_lost_while_saving, Paths.name(path)))
            session.ok(h, NfsNative.fsync(h, fh), App.str(R.string.saving), Paths.name(path))
        }
        unsaved = false
    }

    override fun close() {
        // Closing twice would free the native handle twice (memory corruption), so only the first close counts.
        if (!closing.compareAndSet(false, true)) return
        closed = true
        // Take the handle under the session lock: a read or write still running may reopen it after a reconnect,
        // and the handle it ends up with is the one to close (never one from an older, destroyed connection).
        session.callIfConnected { h ->
            val f = fh
            fh = 0L
            if (f != 0L && gen == session.generation) {
                if (write && NfsNative.fsync(h, f) >= 0) unsaved = false
                NfsNative.close(h, f)
            }
        }
        fh = 0L
        if (unsaved) throw IOException(App.str(R.string.connection_lost_while_saving, Paths.name(path)))
    }
}
