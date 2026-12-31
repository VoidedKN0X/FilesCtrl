package com.vknxworks.filesctrl.fs

import android.content.Context
import com.vknxworks.filesctrl.data.ServerStore
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R

/** Hands out the file system for an id: "local", "net:<server id>", "arc:<archive file>" or "crypt:<vault folder>". */
class VfsRegistry(context: Context, private val servers: ServerStore) {
    val local = LocalVfs(context.applicationContext)
    private val remotes = ConcurrentHashMap<String, RemoteVfs>()
    private val cacheDir = File(context.applicationContext.cacheDir, "archives")
    /** Open archives, most recently used last; a few are kept so going back into one is instant. */
    private val archives = object : LinkedHashMap<String, ArchiveVfs>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArchiveVfs>?) = size > 6
    }

    /** Cryptomator vaults that were opened, locked or unlocked. Never evicted: an unlocked one holds its keys. */
    private val vaults = ConcurrentHashMap<String, CryptoVfs>()

    init {
        // A changed or removed server drops its connection; the next use reconnects with the new settings.
        servers.onChange { id ->
            val old = remotes[id] ?: return@onChange
            if (old.server == servers.get(id)) return@onChange // Saved without changes: keep the connection.
            remotes.remove(id)
            // Closing waits for any running call on that server; never block the main thread on it.
            Thread { old.close() }.start()
        }
    }

    fun find(id: String): Vfs? = when {
        id == LocalVfs.ID -> local
        id.startsWith(RemoteVfs.PREFIX) -> remote(id.removePrefix(RemoteVfs.PREFIX))
        id.startsWith(ArchiveVfs.PREFIX) -> archive(id)
        id.startsWith(CryptoVfs.PREFIX) -> vault(id)
        else -> null
    }

    /** The vault whose folder [id] points at (locked until [CryptoVfs.unlock]); null if that place is gone. */
    fun vault(id: String): CryptoVfs? {
        vaults[id]?.let { return it }
        val loc = CryptoVfs.folderOf(id) ?: return null
        if (find(loc.vfsId) == null) return null
        val path = Paths.normalize(loc.path) ?: return null
        return vaults.getOrPut(id) { CryptoVfs(id, { get(loc.vfsId) }, path) }
    }

    /** Vaults that are unlocked right now. */
    fun unlockedVaults(): List<CryptoVfs> = vaults.values.filter { it.unlocked }

    /**
     * Locks every vault none of [inUse] (vfs ids of running operations) needs, wiping its keys; returns how many
     * are still unlocked because an operation is using them.
     */
    fun lockVaults(inUse: Set<String> = emptySet()): Int {
        val needed = needed(inUse)
        var left = 0
        for (v in vaults.values) {
            if (!v.unlocked) continue
            if (v.id in needed) left++ else v.lock()
        }
        // Locked vaults stay listed (they hold nothing secret), so a vault inside one keeps pointing at the same object.
        return left
    }

    /** Ids of [inUse] and every file system they sit inside (an archive or vault on a server needs that server). */
    private fun needed(inUse: Set<String>): Set<String> {
        val needed = HashSet<String>()
        fun need(id: String) {
            if (!needed.add(id)) return
            if (id.startsWith(ArchiveVfs.PREFIX)) ArchiveVfs.archiveOf(id)?.let { need(it.vfsId) }
            if (id.startsWith(CryptoVfs.PREFIX)) CryptoVfs.folderOf(id)?.let { need(it.vfsId) }
        }
        inUse.forEach(::need)
        return needed
    }

    /**
     * True when any of [ids] (vfs ids) is on a server, directly or because it's an archive or a vault that sits
     * on one (through every archive or vault it's inside). Only phone storage, and archives and vaults that are
     * on it all the way down, count as "not on a server": an id that can't be worked out counts as a server.
     */
    fun onNetwork(ids: Set<String>): Boolean {
        fun network(id: String, depth: Int): Boolean = when {
            id == LocalVfs.ID -> false
            depth >= 16 -> true
            id.startsWith(ArchiveVfs.PREFIX) -> ArchiveVfs.archiveOf(id)?.let { network(it.vfsId, depth + 1) } ?: true
            id.startsWith(CryptoVfs.PREFIX) -> CryptoVfs.folderOf(id)?.let { network(it.vfsId, depth + 1) } ?: true
            else -> true
        }
        return ids.any { network(it, 0) }
    }

    /** The archive file [id] points at, as a folder; null if the place it's in no longer exists. */
    fun archive(id: String): ArchiveVfs? {
        synchronized(archives) { archives[id]?.let { return it } }
        val loc = ArchiveVfs.archiveOf(id) ?: return null
        val inner = find(loc.vfsId) ?: return null
        val v = ArchiveVfs(id, VfsArchiveSource(inner, loc.path, cacheDir))
        synchronized(archives) { return archives.getOrPut(id) { v } }
    }

    /** Reads the archive again next time (e.g. when opened afresh, in case the file changed). Keeps no password. */
    fun forgetArchive(id: String) { synchronized(archives) { archives.remove(id) } }

    fun get(id: String): Vfs = find(id) ?: throw IOException(App.str(R.string.that_server_no_longer_exists))

    fun remote(serverId: String): RemoteVfs? {
        remotes[serverId]?.let { return it }
        // Locked: saved passwords and keys aren't available, so don't start a connection without them.
        if (servers.locked) throw IOException(App.str(R.string.lock_title))
        val s = servers.get(serverId) ?: return null
        // Never tried without the password or key that is saved but can't be opened.
        if (servers.asksAgain(s)) throw IOException(App.str(R.string.server_asks_again, s.title))
        // Facts learned while connecting (an SFTP host key) are saved without dropping the connection.
        return remotes.getOrPut(serverId) { RemoteVfs.create(s) { learned, was -> servers.remember(learned, was) } }
    }

    /** The server's file system only if it's connected now (doesn't start a connection). */
    fun connected(serverId: String): RemoteVfs? = remotes[serverId]?.takeIf { it.connected }

    /**
     * The app locked: closes and forgets every connection (and open archive) that none of [inUse] (vfs ids of
     * running operations) needs, so their saved passwords leave memory now. The ones still in use stay until
     * their operations finish.
     */
    fun closeUnused(inUse: Set<String>) {
        // An archive or vault on a server needs that server too, through every archive or vault it's inside.
        val needed = needed(inUse)
        lockVaults(inUse)
        synchronized(archives) { archives.keys.retainAll(needed) }
        val unused = remotes.keys.filter { RemoteVfs.idFor(it) !in needed }
        val closing = unused.mapNotNull { id -> remotes.remove(id) }
        closing.forEach { try { it.close() } catch (_: Exception) {} }
    }

    /** Closes and forgets every connection (the app locked). They connect again after unlocking. */
    fun closeAll() {
        lockVaults()
        synchronized(archives) { archives.clear() }
        val all = remotes.values.toList()
        remotes.clear()
        all.forEach { try { it.close() } catch (_: Exception) {} }
    }

    /** Drops every connection (e.g. after the app was in the background for a while); they reconnect on use. */
    fun dropAll() = remotes.values.forEach { try { it.drop() } catch (_: Exception) {} }
}

/**
 * An archive file in any file system. Stream formats are read straight from it; zip, 7z and rar need random
 * access, so an archive on a server (or inside another archive) is copied into FilesCtrl's private cache once.
 */
class VfsArchiveSource(private val vfs: Vfs, private val path: String, private val cacheDir: File) : ArchiveSource {
    override val name: String = Paths.name(path)
    private val st by lazy { vfs.stat(path) }
    override val size: Long get() = st.size
    private var local: File? = null

    override fun openStream() = vfs.openRead(path)

    @Synchronized
    override fun localFile(): File {
        local?.let { return it }
        if (vfs is LocalVfs && vfs.direct(path)) return File(path).also { local = it }
        cacheDir.mkdirs()
        // Old copies go after a day, so the cache doesn't grow without end.
        cacheDir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 24 * 3600_000L) it.delete() }
        val key = java.security.MessageDigest.getInstance("SHA-256")
            .digest("${vfs.id}|$path|${st.size}|${st.modified}".toByteArray())
            .joinToString("") { "%02x".format(it) }.take(32)
        val f = File(cacheDir, key)
        if (!f.exists() || f.length() != st.size) {
            val free = cacheDir.usableSpace
            if (st.size > free - 64L * 1024 * 1024) throw IOException(App.str(R.string.not_enough_free_space_on_the_phone, Paths.name(path)))
            val tmp = File(cacheDir, "$key.part")
            try {
                vfs.openRead(path).use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 20) } }
                if (!tmp.renameTo(f)) throw IOException(App.str(R.string.couldn_t_store_a_copy_of_the_archive))
            } finally { tmp.delete() }
        }
        f.setLastModified(System.currentTimeMillis())
        return f.also { local = it }
    }
}
