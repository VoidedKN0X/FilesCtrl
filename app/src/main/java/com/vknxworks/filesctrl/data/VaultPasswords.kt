package com.vknxworks.filesctrl.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R
import com.vknxworks.filesctrl.data.lock.LockVault
import com.vknxworks.filesctrl.data.lock.Locks
import com.vknxworks.filesctrl.data.lock.SealRest
import com.vknxworks.filesctrl.data.lock.TwicePrefs
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cryptomator vault passwords the user chose to remember (never saved otherwise). Stored like the server passwords:
 * encrypted with a non-exportable Android Keystore AES-GCM key and, while the app lock is on, first with the lock's
 * vault key, so they can't be read while FilesCtrl is locked. Entries are keyed by a hash of the vault's location,
 * so the file doesn't even list where the vaults are.
 */
class VaultPasswords(context: Context, private val locks: Locks) {
    private val vault: LockVault get() = locks.current
    private val sp = TwicePrefs.of(context, "vault_passwords")

    /** Something was saved and neither it nor its copy can be read. Nothing is saved until [forgetAll]. */
    var unreadable by mutableStateOf(sp.unreadable)
        private set

    /** How many are saved, for Settings. */
    var count by mutableIntStateOf(sp.all.size)
        private set

    private fun key(vaultId: String): String =
        MessageDigest.getInstance("SHA-256").digest(vaultId.toByteArray()).joinToString("") { "%02x".format(it) }

    fun has(vaultId: String): Boolean = sp.contains(key(vaultId))

    /** The saved password, or null when none is saved or it can't be read now (the app is locked). */
    fun get(vaultId: String): CharArray? {
        val stored = sp.getString(key(vaultId), null) ?: return null
        val plain = decrypt(stored) ?: return null
        val pw = if (LockVault.isSealed(plain)) vault.open(plain) ?: return null else plain
        return pw.toCharArray()
    }

    /** Nothing is saved while [block] runs, so the lock can go off: see [ServerStore.alone]. */
    fun <T> alone(block: () -> T): T = synchronized(this, block)

    /** Saves [password] for [vaultId]. Throws IOException (and saves nothing) if it can't be encrypted. */
    @Synchronized
    fun save(vaultId: String, password: CharArray) {
        val s = String(password)
        val sealed = if (vault.enabled) vault.seal(s) ?: throw IOException(App.str(R.string.filesctrl_is_locked_unlock_it_to)) else s
        if (!sp.edit().putString(key(vaultId), encrypt(sealed)).commit()) throw notSaved()
        count = sp.all.size
    }

    /** False: it couldn't be deleted from the phone, so it is still saved. */
    @Synchronized
    fun forget(vaultId: String): Boolean {
        val k = key(vaultId)
        val gone = sp.goneOrAsBefore(k) { sp.edit().remove(k).commit() }
        count = sp.all.size
        return gone
    }

    /** Looks again after [unreadable]. */
    fun retryUnreadable() {
        if (!sp.reload()) return
        unreadable = sp.unreadable
        count = sp.all.size
    }

    /** Deletes all of them, also what couldn't be read, with its copies. False: something is left on the phone. */
    @Synchronized
    fun forgetAll(): Boolean {
        val gone = sp.goneOrAsBefore("") { sp.forget() }
        unreadable = sp.unreadable
        count = sp.all.size
        return gone
    }

    private val rest = SealRest({ if (unreadable) null else sp.all.values.map { it as? String ?: "?" } }, ::decrypt) {
        rewrite { plain -> if (LockVault.isSealed(plain)) plain else vault.seal(plain) }
    }

    /** The app lock is on (its vault is open): encrypts every saved password with its key too. True when all of them are, and saved. */
    fun sealAll(): Boolean = rest.run()

    /**
     * The app lock is being turned off (still unlocked): back to Keystore-only encryption. Each is read once, and all are
     * saved together. Throws, with nothing changed, when one can't be opened now or can't be saved: the lock's key would go.
     */
    @Synchronized
    fun unsealAll() {
        if (unreadable) throw IOException(App.str(R.string.lock_off_not_now))
        val next = unsealed(sp.all, locks.aside.isNotEmpty(), ::decrypt, vault::open) ?: throw IOException(App.str(R.string.lock_off_not_now))
        val edit = sp.edit()
        next.forEach { (k, plain) -> edit.putString(k, encrypt(plain)) }
        if (!edit.commit()) throw notSaved()
        count = sp.all.size
    }

    /** Throws while a password can't be opened: the lock's key may still be needed for it. */
    fun checkUnsealable() {
        if (mayHoldMore() || sealedByOther() && locks.aside.isEmpty()) throw IOException(App.str(R.string.lock_off_not_now))
    }

    // ---------------------------------------------------------------- a lock that was set aside

    private fun plains(): Map<String, String?> = sp.all.mapValues { (_, v) -> (v as? String)?.let(::decrypt) }

    /** Something is saved that the lock that counts doesn't open (while it is locked: anything it sealed). */
    fun sealedByOther(): Boolean = plains().values.any { it != null && LockVault.isSealed(it) && vault.open(it) == null }

    /** The phone's secure storage doesn't give the key of something, so it can't be told which lock it needs. */
    fun mayHoldMore(): Boolean = unreadable || plains().values.any { it == null }

    /** The vault's password is saved, but only a lock that was set aside opens it. */
    fun asksAgain(vaultId: String): Boolean = has(vaultId) && get(vaultId) == null

    /**
     * Opens what only [old] (open now) opens and saves it with the lock that counts. Checked before it is written and
     * read back after; throws when it isn't there. True when there was something.
     */
    @Synchronized
    fun openWith(old: LockVault): Boolean {
        val found = plains().filterValues { it != null && LockVault.isSealed(it) && vault.open(it) == null }
            .mapNotNull { (k, v) -> old.open(v!!)?.let { k to it } }.toMap()
        if (found.isEmpty()) return false
        val next = found.mapValues { (_, plain) -> encrypt(if (vault.enabled) vault.seal(plain) ?: throw notSaved() else plain) }
        fun right(stored: String?, plain: String) =
            stored?.let(::decrypt)?.let { if (LockVault.isSealed(it)) vault.open(it) else it } == plain
        if (!next.all { (k, v) -> right(v, found.getValue(k)) }) throw notSaved()
        val edit = sp.edit()
        next.forEach { (k, v) -> edit.putString(k, v) }
        if (!edit.commit() || !found.all { (k, plain) -> right(sp.getString(k, null), plain) }) throw notSaved()
        return true
    }

    private fun notSaved() = IOException(App.str(R.string.not_saved))

    /** Your choice: forgets the passwords only an older lock opens. */
    @Synchronized
    fun forgetSealedByOther() {
        val edit = sp.edit()
        plains().filterValues { it != null && LockVault.isSealed(it) && vault.open(it) == null }.keys.forEach(edit::remove)
        if (!edit.commit()) throw notSaved()
        count = sp.all.size
    }

    @Synchronized
    private fun rewrite(change: (String) -> String?): Boolean {
        val edit = sp.edit()
        for ((k, v) in sp.all) {
            val plain = (v as? String)?.let(::decrypt)
            // What can't be opened now stays as it is: it may open again later.
            val next = plain?.let(change) ?: continue
            edit.putString(k, encrypt(next))
        }
        return edit.commit().also { count = sp.all.size }
    }

    private val secrets = com.vknxworks.filesctrl.data.crypto.KeystoreText("filesctrl_vault_passwords")
    private fun encrypt(plain: String): String = secrets.encrypt(plain)
    private fun decrypt(stored: String): String? = if (com.vknxworks.filesctrl.data.crypto.KeystoreText.isEncrypted(stored)) secrets.decrypt(stored) else null
}

/**
 * What [all] says without the lock, for turning it off: each value opened with [decrypt], and with [open] when it is sealed.
 * Null when one can't be opened now. With an older lock kept ([aside]), what is sealed and doesn't open is that one's, and
 * stays as it is.
 */
internal fun unsealed(all: Map<String, *>, aside: Boolean, decrypt: (String) -> String?, open: (String) -> String?): Map<String, String>? {
    val next = HashMap<String, String>()
    for ((k, v) in all) {
        val plain = (v as? String)?.let(decrypt) ?: return null
        val opened = if (LockVault.isSealed(plain)) open(plain) else plain
        if (opened != null) next[k] = opened else if (!aside) return null
    }
    return next
}
