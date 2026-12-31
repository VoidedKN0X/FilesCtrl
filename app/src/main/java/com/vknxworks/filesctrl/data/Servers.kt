package com.vknxworks.filesctrl.data

import com.vknxworks.filesctrl.data.lock.TwicePrefs
import android.content.Context
import com.vknxworks.filesctrl.data.crypto.KeystoreText
import com.vknxworks.filesctrl.data.crypto.PrefTexts
import com.vknxworks.filesctrl.data.crypto.SealedEntry
import com.vknxworks.filesctrl.data.crypto.SealedPrefs
import com.vknxworks.filesctrl.data.crypto.SealedText
import com.vknxworks.filesctrl.data.lock.LockVault
import com.vknxworks.filesctrl.data.lock.Locks
import com.vknxworks.filesctrl.data.lock.SealRest
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R

/** Network file system protocols FilesCtrl can connect to. */
enum class Proto(val label: String, val defaultPort: Int) {
    NFS("NFS", 0),
    SMB("SMB", 445),
    SFTP("SFTP", 22),
    FTP("FTP", 21),
    WEBDAV("WebDAV", 80);

    fun port(secure: Boolean): Int = when {
        this == WEBDAV && secure -> 443
        else -> defaultPort
    }
}

/** A saved network location. Which fields matter depends on [type]. */
data class NetServer(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: Proto = Proto.NFS,
    val name: String = "",
    val host: String = "",
    /** 0 = the protocol's default. For NFS: the NFS port (0 = portmapper / 2049). */
    val port: Int = 0,
    /** NFS: export path. SMB: "share" or "share/folder" (empty = list shares). Others: starting folder. */
    val path: String = "",
    val username: String = "",
    val password: String = "",
    /** SMB only. */
    val domain: String = "",
    /** SFTP only: private key text (OpenSSH/PEM); [password] is its passphrase when set. */
    val privateKey: String = "",
    /** SFTP only: fingerprint of the server's host key ("SHA256:…"), saved once the user confirms it. */
    val hostKey: String = "",
    /** FTPS / WebDAV over HTTPS with [insecureTls]: SHA-256 of the self-signed certificate the user accepted. */
    val certPin: String = "",
    /** SMB only: refuse servers that don't sign messages (protects against tampering). */
    val smbSigning: Boolean = true,
    /** SMB only: encrypt traffic (SMB 3). */
    val smbEncrypt: Boolean = false,
    /** SMB only: connect as guest, without a username. */
    val guest: Boolean = false,
    /** FTP: FTPS (explicit TLS). WebDAV: HTTPS. */
    val secure: Boolean = false,
    /** Accept self-signed / untrusted TLS certificates (FTPS, WebDAV over HTTPS). */
    val insecureTls: Boolean = false,
    /**
     * WebDAV over plain HTTP: the server address the user accepted the "unencrypted connection" warning for.
     * Empty = not accepted. Nothing is sent to an http:// WebDAV server unless this matches [host].
     */
    val httpAcceptedHost: String = "",
    val readOnly: Boolean = false,
    val timeoutSec: Int = 10,
    // NFS
    /** 0 = automatic (try v3, then v4), 3, 4 (4.0) or 42 (4.2). */
    val version: Int = 0,
    val uid: Int = 1000,
    val gid: Int = 1000,
    val mountPort: Int = 0,
    /** SFTP only: the id of another saved SFTP server to connect through (a jump host, like ssh -J); "" = direct. */
    val jumpId: String = "",
) {
    val title: String get() = name.ifBlank { host }
    val effectivePort: Int get() = if (port > 0) port else type.port(secure)

    /** WebDAV over plain HTTP (not encrypted). FTP without TLS is its own protocol and isn't counted here. */
    val isPlainHttp: Boolean get() = type == Proto.WEBDAV && !secure

    /** Plain HTTP WebDAV the user accepted the warning for, for this exact address. */
    val httpAccepted: Boolean
        get() = isPlainHttp && httpAcceptedHost.isNotBlank() && httpAcceptedHost.trim().equals(host.trim(), ignoreCase = true)
    val scheme: String
        get() = when (type) {
            Proto.NFS -> "nfs"
            Proto.SMB -> "smb"
            Proto.SFTP -> "sftp"
            Proto.FTP -> if (secure) "ftps" else "ftp"
            Proto.WEBDAV -> if (secure) "davs" else "dav"
        }

    /** e.g. smb://nas/media — for display and "copy path". */
    fun url(innerPath: String = "/"): String {
        val base = "/" + path.trim('/')
        val full = (base.trimEnd('/') + "/" + innerPath.trimStart('/')).trimEnd('/').ifEmpty { "/" }
        val defaultPort = port <= 0 || port == type.port(secure)
        return "$scheme://$host${if (defaultPort) "" else ":$port"}$full"
    }

    // NFS names kept for the NFS client.
    val export: String get() = path.ifBlank { "/" }
    val nfsPort: Int get() = if (type == Proto.NFS) port else 0

    fun toJson(seal: (String) -> String): JSONObject = JSONObject()
        .put("id", id).put("type", type.name).put("name", name).put("host", host).put("port", port)
        .put("path", path).put("username", username).put("password", seal(password)).put("domain", domain)
        .put("privateKey", seal(privateKey)).put("hostKey", hostKey).put("certPin", certPin).put("secure", secure)
        .put("smbSigning", smbSigning).put("smbEncrypt", smbEncrypt).put("guest", guest)
        .put("insecureTls", insecureTls).put("httpAcceptedHost", httpAcceptedHost).put("readOnly", readOnly).put("timeoutSec", timeoutSec)
        .put("version", version).put("uid", uid).put("gid", gid).put("mountPort", mountPort).put("jumpId", jumpId)

    companion object {
        fun fromJson(o: JSONObject, open: (String) -> String): NetServer {
            val type = try { Proto.valueOf(o.optString("type", "NFS")) } catch (_: Exception) { Proto.NFS }
            return NetServer(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                type = type,
                name = o.optString("name"),
                host = o.optString("host"),
                // Older versions saved NFS shares with "export" and "nfsPort".
                port = if (o.has("port")) o.optInt("port", 0) else o.optInt("nfsPort", 0),
                path = if (o.has("path")) o.optString("path") else o.optString("export", "/"),
                username = o.optString("username"),
                password = open(o.optString("password")),
                domain = o.optString("domain"),
                privateKey = open(o.optString("privateKey")),
                hostKey = o.optString("hostKey"),
                certPin = o.optString("certPin"),
                smbSigning = o.optBoolean("smbSigning", true),
                smbEncrypt = o.optBoolean("smbEncrypt", false),
                // Older versions connected SMB servers without a username as guest; keep them working.
                guest = if (o.has("guest")) o.optBoolean("guest", false) else type == Proto.SMB && o.optString("username").isBlank(),
                secure = o.optBoolean("secure", false),
                insecureTls = o.optBoolean("insecureTls", false),
                httpAcceptedHost = o.optString("httpAcceptedHost"),
                readOnly = o.optBoolean("readOnly", false),
                timeoutSec = o.optInt("timeoutSec", 10),
                version = o.optInt("version", 0),
                uid = o.optInt("uid", 1000),
                gid = o.optInt("gid", 1000),
                mountPort = o.optInt("mountPort", 0),
                jumpId = o.optString("jumpId"),
            )
        }
    }
}

/** This server with the host key that a connection with [s] learned in place of [was]; null when it isn't that server and key any more. */
internal fun NetServer.withLearned(s: NetServer, was: String): NetServer? =
    if (host != s.host || port != s.port || type != s.type || hostKey != was || hostKey == s.hostKey) null else copy(hostKey = s.hostKey)

/**
 * Saved servers, observable from Compose. Passwords and keys are encrypted with an Android Keystore key and,
 * while the app lock is on, also with the lock's vault key: while the app is locked they aren't in memory and
 * can't be decrypted ([locked]); servers are still listed, without their secrets.
 *
 * The saved list is read and decrypted on a background thread when the store is created (each secret is a call
 * into the system Keystore, which is too slow for app start). Everything that reads or changes the list waits
 * for that first load, so nothing can ever see the list, a password or [locked] before they are ready.
 *
 * The whole list (addresses, folders, user names, the saved host keys and certificate pins, and the already
 * encrypted passwords) is also encrypted at rest with the app's data key ([SealedPrefs]); the same background
 * load gets that key first. A list from before that is still read, and is then replaced by its encrypted copy.
 * Without a data key the list is read and written as before. A sealed list that can't be opened is never
 * overwritten ([unreadable]): no servers are listed, so nothing can connect without its saved host key or pin.
 */
class ServerStore(context: Context, private val locks: Locks, private val sealer: SealedPrefs) {
    private val vault: LockVault get() = locks.current
    private val entry = SealedEntry(PrefTexts(TwicePrefs.of(context, "servers")), sealer)
    private val secrets = KeystoreText("filesctrl_servers")
    /** The list itself. Only for code in this class that runs after, or as part of, the first load. */
    private val items = mutableStateListOf<NetServer>()

    /** Opens when the first load has finished (whether or not it could read anything). */
    private val loaded = java.util.concurrent.CountDownLatch(1)

    /** The saved servers. Waits for the first load. */
    val all: SnapshotStateList<NetServer>
        get() {
            awaitLoaded()
            return items
        }
    private val listeners = mutableListOf<(String) -> Unit>()

    /**
     * Server id -> the password and key that are saved but not in memory: all of them while the app is locked, and after
     * that only what can't be opened. They are written back as they are until you type a new one.
     */
    private val kept = HashMap<String, KeptSecrets>()

    /** Servers whose saved password or key can't be opened though FilesCtrl is unlocked. Observable from Compose. */
    private var asking by mutableStateOf(emptySet<String>())

    /** Nothing is sent to [s]: its saved password or key can't be opened, and you didn't type a new one. */
    fun asksAgain(s: NetServer): Boolean =
        s.id in asking && s.password.isEmpty() && s.privateKey.isEmpty() && s.type != Proto.NFS && !s.guest

    /** The app is locked: saved passwords and keys can't be used. */
    @Volatile private var lockedNow = false
    val locked: Boolean
        get() {
            awaitLoaded()
            return lockedNow
        }

    /** Not only the key is missing: the file itself can't be read, nor its copy. */
    val damaged: Boolean get() = entry.damaged

    /** The saved list is sealed and can't be opened: it stays as it is, and nothing is written over it. */
    @Volatile private var unreadableNow = false

    /**
     * The saved list is encrypted and can't be opened (the key in the phone's secure storage is gone or changed).
     * Observable from Compose; the Places tab says so instead of showing an empty list.
     */
    var unreadable by mutableStateOf(false)
        private set

    init {
        // Last of the fields above, so the loading thread never sees one that isn't set yet.
        Thread({
            try {
                // The data key first: it asks the secure hardware, and is made at the first start.
                sealer.prepare { entry.needsKey() }
                load()
                sealStored()
            } finally {
                loaded.countDown()
            }
        }, "servers-load").start()
    }

    /**
     * Blocks until the first load is done. Never call it while holding this object's lock (the load needs it),
     * and never from [load] or anything it calls.
     */
    fun awaitLoaded() {
        if (loaded.count == 0L) return
        var interrupted = false
        while (true) {
            try {
                loaded.await()
                break
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
    }

    @Synchronized
    private fun load() {
        entry.reload()
        val raw = if (entry.shut()) null else entry.read() ?: "[]"
        val list = ArrayList<NetServer>()
        val keptNow = HashMap<String, KeptSecrets>()
        // Very old versions saved passwords and keys as plain text; they're encrypted again below.
        var plainSecrets = false
        // Null: sealed and it can't be opened, or not a list: kept exactly as it is, and nothing listed.
        val read = raw != null && try {
            val arr = withOlder(JSONArray(raw))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val rawPw = o.optString("password")
                val rawKey = o.optString("privateKey")
                if (listOf(rawPw, rawKey).any { it.isNotEmpty() && !KeystoreText.isEncrypted(it) }) plainSecrets = true
                val (pw, keptPw) = opened(rawPw)
                val (key, keptKey) = opened(rawKey)
                val s = NetServer.fromJson(o) { "" }.copy(password = pw, privateKey = key)
                KeptSecrets(keptPw, keptKey).let { if (!it.none) keptNow[s.id] = it }
                list += s
            }
            true
        } catch (_: Exception) {
            false
        }
        kept.clear()
        if (!read) {
            items.clear()
            asking = emptySet()
            lockedNow = vault.enabled && !vault.isOpen
            unreadableNow = true
            unreadable = true
            return
        }
        unreadableNow = false
        unreadable = false
        kept.putAll(keptNow)
        lockedNow = vault.enabled && !vault.isOpen
        items.clear()
        items.addAll(list)
        showAsking()
        // Re-save plain-text secrets encrypted straight away, without asking to sign in again. While locked
        // they're left as they are until the next unlock.
        if (plainSecrets && !lockedNow) {
            try { persist() } catch (_: java.io.IOException) {}
        }
    }

    /** A saved password or key: its text, or how it is kept when it doesn't open now. */
    private fun opened(stored: String): Pair<String, Kept?> {
        val plain = secrets.decrypt(stored) ?: return "" to Kept.Stuck(stored)
        if (!LockVault.isSealed(plain)) return plain to null
        return vault.open(plain)?.let { it to null } ?: ("" to Kept.Sealed(plain))
    }

    private fun showAsking() {
        asking = if (lockedNow) emptySet() else kept.keys.toSet()
    }

    /** [now] with the servers of lists that were kept aside and open again; saved like that before those copies go. */
    private fun withOlder(now: JSONArray): JSONArray {
        val older = entry.older()
        if (older.isEmpty()) return now
        val all = JSONArray(now.toString())
        val ids = (0 until all.length()).mapTo(HashSet()) { all.getJSONObject(it).optString("id") }
        val done = older.filterValues { text ->
            runCatching {
                val more = JSONArray(text)
                for (i in 0 until more.length()) more.getJSONObject(i).let { if (ids.add(it.optString("id"))) all.put(it) }
            }.isSuccess
        }.keys
        return if (entry.writeWith(all.toString(), done)) all else now
    }

    /**
     * Replaces a list from before encryption at rest by its encrypted copy: the same text, sealed, checked by
     * opening it again ([SealedText.seal]) and written by SharedPreferences in one step (it keeps the old file as
     * a backup until the new one is on disk). If anything fails, the ordinary text simply stays in use and the
     * next start tries again. Part of the first load.
     */
    @Synchronized
    private fun sealStored() {
        try {
            if (unreadableNow) return
            if (!entry.isSealed()) entry.read()?.let(entry::write)
        } catch (_: Exception) {
        }
    }

    /**
     * Tries to open a saved list that couldn't be opened again ([unreadable]). Slow (it reads the Keystore): call
     * it off the main thread, after the data key was asked for again ([SealedPrefs.retry]).
     */
    fun retryUnreadable() {
        awaitLoaded()
        if (!unreadableNow) return
        synchronized(this) { load() }
        if (!unreadableNow) items.toList().forEach { s -> listeners.forEach { it(s.id) } }
    }

    /**
     * Your choice for a saved list that can't be opened: starts with no servers. What can't be opened is kept aside
     * ([SealedEntry.setAside]). Does nothing unless the list is [unreadable].
     */
    fun startEmpty() {
        awaitLoaded()
        synchronized(this) {
            if (!unreadableNow) return
            if (!entry.setAside()) return
            kept.clear()
            asking = emptySet()
            items.clear()
            lockedNow = vault.enabled && !vault.isOpen
            unreadableNow = false
            unreadable = false
        }
    }

    /** The app locked (call before the vault closes): drop every password and key from memory. */
    fun lockSecrets() {
        awaitLoaded()
        lockSecretsNow()
    }

    @Synchronized
    private fun lockSecretsNow() {
        if (!vault.enabled) return
        for (i in items.indices) {
            val s = items[i]
            if (s.password.isEmpty() && s.privateKey.isEmpty()) continue
            val old = kept[s.id]
            fun keep(value: String, before: Kept?) = if (value.isEmpty()) before else Kept.Sealed(seal(value))
            kept[s.id] = KeptSecrets(keep(s.password, old?.password), keep(s.privateKey, old?.privateKey))
            items[i] = s.copy(password = "", privateKey = "")
        }
        lockedNow = true
        showAsking()
    }

    /** The app unlocked: decrypt the passwords and keys again. Open connections made without them are dropped. */
    fun unlockSecrets() {
        awaitLoaded()
        val ids = synchronized(this) {
            val had = kept.keys.toList()
            load()
            had
        }
        ids.forEach { id -> listeners.forEach { it(id) } }
    }

    private val rest = SealRest(::storedSecrets, secrets::decrypt) { if (unreadableNow) false else { persist(); true } }

    /** The passwords and keys as they are saved; null when the list can't be read. */
    private fun storedSecrets(): List<String>? = if (unreadableNow) null else runCatching {
        val arr = JSONArray(entry.read() ?: "[]")
        (0 until arr.length()).flatMap { i -> arr.getJSONObject(i).let { listOf(it.optString("password"), it.optString("privateKey")) } }
    }.getOrNull()

    /** The app lock is on (vault open): encrypts everything with its key too. True when all of it is, and saved. */
    fun sealAll(): Boolean {
        awaitLoaded()
        return rest.run()
    }

    /**
     * Nothing else reads a sign-in to save it, or saves one, while [block] runs. For turning the lock off: what is saved
     * after [unsealAll] would be sealed with the lock's key again, and lost with it. The app can't lock in between either.
     */
    fun <T> alone(block: () -> T): T {
        awaitLoaded()
        return synchronized(this, block)
    }

    /** The app lock is being turned off (still unlocked, within [alone]): save with the Keystore key only. */
    fun unsealAll() {
        // The lock's key goes away after this: not while anything is still encrypted with it. What belongs to a lock that
        // was set aside stays as it is.
        val mine = kept.values.any { it.stuck || it.sealed && locks.aside.isEmpty() }
        // Locked just now: what looks like another lock's may be this one's.
        if (unreadableNow || lockedNow || mine) throw java.io.IOException(App.str(R.string.lock_off_not_now))
        write(serialize(items, kept, plain = true))
    }

    // ---------------------------------------------------------------- a lock that was set aside

    /** Something is saved that this lock doesn't open and an older one may. Null while locked: it can't be told then. */
    fun sealedByOther(): Boolean? {
        awaitLoaded()
        return synchronized(this) { if (lockedNow) null else kept.values.any { it.sealed } }
    }

    /** There is more that an older lock may be needed for, but it can't even be looked at now. */
    fun mayHoldMore(): Boolean {
        awaitLoaded()
        return synchronized(this) { unreadableNow || entry.hasAside() || kept.values.any { it.stuck } }
    }

    /** A list from before "Start without them" is still kept; its passwords belong to the lock of that moment. */
    fun hasAside(): Boolean = entry.hasAside()

    /**
     * Opens what only [old] (a lock that was set aside, open now) opens, and saves it with the lock that counts. A
     * password you typed since stays. Checked before it is written and read back after; throws when it isn't there, and
     * then [old] has to stay. True when there was something.
     */
    fun openWith(old: LockVault): Boolean {
        awaitLoaded()
        val changed = synchronized(this) {
            if (unreadableNow || lockedNow) throw java.io.IOException(App.str(R.string.not_saved))
            val next = items.toMutableList()
            val left = HashMap(kept)
            val ids = ArrayList<String>()
            for ((i, s) in items.withIndex()) {
                val (server, rest) = kept[s.id]?.openInto(s, old::open) ?: continue
                next[i] = server
                if (rest.none) left.remove(s.id) else left[s.id] = rest
                ids += s.id
            }
            if (ids.isEmpty()) return false
            val json = serialize(next, left)
            if (!opensAs(json, next.filter { it.id in ids })) throw java.io.IOException(App.str(R.string.not_saved))
            write(json)
            if (entry.read() != json) throw java.io.IOException(App.str(R.string.not_saved))
            kept.clear()
            kept.putAll(left)
            items.clear()
            items.addAll(next)
            showAsking()
            ids
        }
        changed.forEach { id -> listeners.forEach { it(id) } }
        return true
    }

    /** What is about to be saved really opens again, as the passwords and keys of [servers]. */
    private fun opensAs(json: String, servers: List<NetServer>): Boolean {
        val arr = JSONArray(json)
        val saved = (0 until arr.length()).associate { i -> arr.getJSONObject(i).let { it.optString("id") to it } }
        return servers.all { s ->
            val o = saved[s.id] ?: return false
            opened(o.optString("password")).first == s.password && opened(o.optString("privateKey")).first == s.privateKey
        }
    }

    /** Your choice: forgets the passwords and keys only an older lock opens. The servers stay. */
    fun forgetSealedByOther() {
        awaitLoaded()
        val ids = synchronized(this) {
            if (unreadableNow || lockedNow) throw java.io.IOException(App.str(R.string.not_saved))
            val left = kept.mapValues { (_, k) -> KeptSecrets(k.password as? Kept.Stuck, k.privateKey as? Kept.Stuck) }.filterValues { !it.none }
            write(serialize(items, left))
            val gone = kept.keys - left.keys
            kept.clear()
            kept.putAll(left)
            showAsking()
            gone
        }
        ids.forEach { id -> listeners.forEach { it(id) } }
    }

    fun get(id: String): NetServer? = all.firstOrNull { it.id == id }

    /** Called with a server id whenever that server is changed or removed. */
    fun onChange(l: (String) -> Unit) { listeners += l }

    /**
     * Saves [s]. Throws [java.io.IOException] (and changes nothing) if its password or key can't be encrypted,
     * rather than silently saving it without them.
     */
    fun save(s: NetServer) {
        awaitLoaded()
        // Nothing is saved next to (or over) a list that couldn't be opened.
        if (unreadableNow) throw java.io.IOException(App.str(R.string.unreadable_cant_save_server))
        synchronized(this) {
            val i = items.indexOfFirst { it.id == s.id }
            write(serialize(items.toMutableList().apply { if (i >= 0) set(i, s) else add(s) }, kept))
            if (i >= 0) items[i] = s else items += s
            kept[s.id]?.after(s)?.let { if (it.none) kept.remove(s.id) else kept[s.id] = it }
            showAsking()
        }
        listeners.forEach { it(s.id) }
    }

    /**
     * A connection with [s] learned a better form of its host key, which was [was]. Only that is taken over, without
     * dropping the connection: you may have changed the server since, and a password doesn't come back in memory here.
     */
    fun remember(s: NetServer, was: String) {
        awaitLoaded()
        synchronized(this) {
            val i = items.indexOfFirst { it.id == s.id }
            if (i < 0) return
            items[i] = items[i].withLearned(s, was) ?: return
            try { persist() } catch (_: java.io.IOException) {} // Kept in memory; saved with the next change.
        }
    }

    /** Removes it for good. Throws [java.io.IOException] (and changes nothing) when that couldn't be saved. */
    fun remove(id: String) {
        awaitLoaded()
        if (unreadableNow) throw java.io.IOException(App.str(R.string.unreadable_cant_save_server))
        synchronized(this) {
            try {
                entry.write(serialize(items.filter { it.id != id }, kept - id))
            } catch (e: java.io.IOException) {
                throw java.io.IOException(App.str(R.string.not_removed), e)
            }
            items.removeAll { it.id == id }
            kept.remove(id)
            showAsking()
        }
        listeners.forEach { it(id) }
    }

    /** Sealing and saving in one go, as everywhere here: in between, the lock may not go off (see [alone]). */
    @Synchronized
    private fun persist() = write(serialize(items, kept))

    @Synchronized
    private fun serialize(list: List<NetServer>, kept: Map<String, KeptSecrets>, plain: Boolean = false): String {
        val arr = JSONArray()
        val seal: (String) -> String = { if (plain) it else seal(it) }
        list.forEach { s ->
            val k = kept[s.id]
            arr.put(
                s.toJson { "" }
                    .put("password", KeptSecrets.stored(s.password, k?.password, seal, secrets::encrypt))
                    .put("privateKey", KeptSecrets.stored(s.privateKey, k?.privateKey, seal, secrets::encrypt)),
            )
        }
        return arr.toString()
    }

    /** With the app lock on, a secret is encrypted with the vault key first. Empty stays empty. */
    private fun seal(plain: String): String {
        if (plain.isEmpty() || !vault.enabled) return plain
        return vault.seal(plain) ?: throw java.io.IOException(App.str(R.string.filesctrl_is_locked_unlock_it_to))
    }

    private fun write(json: String) {
        // Never over a saved list that couldn't be opened: it stays until it opens again or is given up.
        if (unreadableNow) return
        try {
            entry.write(json)
        } catch (e: java.io.IOException) {
            throw java.io.IOException(App.str(R.string.not_saved), e)
        }
    }
}
