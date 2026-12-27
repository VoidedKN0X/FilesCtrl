package com.vknxworks.filesctrl.data

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.data.lock.TwicePrefs
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * App lock preferences: when to lock again and whether to hide the app's content. The PIN and keys live in
 * [com.vknxworks.filesctrl.data.lock.LockVault].
 *
 * [pinSet] and the PIN functions below are only for the lock of FilesCtrl 1.1.4 and older (a salted PBKDF2
 * hash): the first correct PIN moves it to the vault and deletes it.
 */
class LockSettings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = TwicePrefs.of(context.applicationContext, "app_lock")

    /** They can't be read, nor their copy: what hides is on, FilesCtrl locks as soon as you leave, and nothing is saved. */
    val unreadable: Boolean get() = prefs.unreadable

    /** Looks again after [unreadable]. */
    fun reload() {
        if (prefs.reload()) readAgain()
    }

    /** Your own choice: goes on with the defaults; what can't be read is put aside. */
    fun startNew(): Boolean = prefs.startNew().also { if (it) readAgain() }

    private fun readAgain() {
        _pinSet = prefs.contains(KEY_PIN_HASH)
        _bio = prefs.getBoolean(KEY_BIOMETRIC, false)
        _timeout = savedTimeout()
        _hideShots = hides(KEY_HIDE_SCREENSHOTS)
        _hideRecents = hides(KEY_HIDE_RECENTS)
    }

    private fun hides(key: String) = prefs.unreadable || prefs.getBoolean(key, false)

    private var _pinSet by mutableStateOf(prefs.contains(KEY_PIN_HASH))
    val pinSet: Boolean get() = _pinSet

    private var _bio by mutableStateOf(prefs.getBoolean(KEY_BIOMETRIC, false))
    var biometricEnabled: Boolean
        get() = _pinSet && _bio
        set(v) { _bio = v; prefs.edit().putBoolean(KEY_BIOMETRIC, v).apply() }

    /**
     * How long the app may sit in the background before it locks again: 0 = as soon as you leave, -1 = only when
     * the app restarts. Older versions offered 30 s, which now counts as "as soon as you leave" (never less safe).
     */
    private var _timeout by mutableIntStateOf(savedTimeout())
    private fun savedTimeout() =
        if (prefs.contains(KEY_LOCK_TIMEOUT)) prefs.getInt(KEY_LOCK_TIMEOUT, 0)
        else when (prefs.getInt(KEY_LOCK_AFTER, 0)) { 60 -> 60; 300 -> 300; 900 -> 900; else -> 0 }
    var lockTimeoutSeconds: Int
        get() = _timeout
        set(v) { if (!App.settingsKept()) return; _timeout = v; prefs.edit().putInt(KEY_LOCK_TIMEOUT, v).remove(KEY_LOCK_AFTER).apply() }

    init {
        // Before 1.2.3 one setting, "Hide in screenshots and recent apps", did both. Only a choice the user made
        // themselves is kept: turned on, both new switches are on; otherwise both start off.
        if (prefs.contains(KEY_HIDE)) {
            val on = prefs.getBoolean(KEY_HIDE, false)
            val edit = prefs.edit().remove(KEY_HIDE).remove(KEY_HIDE_SEPARATE)
            if (on) edit.putBoolean(KEY_HIDE_SCREENSHOTS, true).putBoolean(KEY_HIDE_RECENTS, true)
            edit.commit()
        }
    }

    /** FLAG_SECURE: screenshots and screen recordings show a blank screen. Off by default. */
    private var _hideShots by mutableStateOf(hides(KEY_HIDE_SCREENSHOTS))
    var hideScreenshots: Boolean
        get() = _hideShots
        set(v) { if (!App.settingsKept()) return; _hideShots = v; prefs.edit().putBoolean(KEY_HIDE_SCREENSHOTS, v).apply() }

    /** The recent-apps view shows a blank card instead of the app. Off by default. */
    private var _hideRecents by mutableStateOf(hides(KEY_HIDE_RECENTS))
    var hideRecents: Boolean
        get() = _hideRecents
        set(v) { if (!App.settingsKept()) return; _hideRecents = v; prefs.edit().putBoolean(KEY_HIDE_RECENTS, v).apply() }

    /** Lets the lock screen submit as soon as enough digits are entered. */
    val pinLength: Int get() = prefs.getInt(KEY_PIN_LENGTH, 0)

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(KEY_PIN_SALT, b64(salt))
            .putString(KEY_PIN_HASH, b64(hash(pin, salt)))
            .putInt(KEY_PIN_LENGTH, pin.length)
            .putInt(KEY_FAILED, 0)
            .apply()
        _pinSet = true
    }

    /** The lock was being turned on or off: some saved passwords may not be encrypted with its key. Cleared when all are, or it is off. */
    val sealAgain: Boolean get() = prefs.getBoolean(KEY_SEAL_AGAIN, false)

    /** False: it couldn't be saved. */
    fun markSealAgain(on: Boolean): Boolean =
        prefs.edit().apply { if (on) putBoolean(KEY_SEAL_AGAIN, true) else remove(KEY_SEAL_AGAIN) }.commit()

    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_LENGTH).remove(KEY_PIN_HASH).remove(KEY_PIN_SALT)
            .remove(KEY_BIOMETRIC).remove(KEY_FAILED).remove(KEY_LOCKOUT_UNTIL)
            .remove(KEY_LOCKOUT_REMAINING).remove(KEY_LOCKOUT_BASE).remove(KEY_LOCKOUT_BOOT)
            .apply()
        _pinSet = false
        _bio = false
        com.vknxworks.filesctrl.ui.lock.clearLegacyBiometricKey()
    }

    fun checkPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null)?.let(::unb64) ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null)?.let(::unb64) ?: return false
        return MessageDigest.isEqual(expected, hash(pin, salt))
    }

    /** Wrong-PIN counter that survives restarts, so killing the app doesn't reset the lockout. */
    var failedAttempts: Int
        get() = prefs.getInt(KEY_FAILED, 0)
        set(v) { prefs.edit().putInt(KEY_FAILED, v).commit() }

    /**
     * Wrong-PIN lockout, measured with the monotonic clock so changing the date/time can't end it. The remaining
     * time is saved with the elapsedRealtime and boot count it was measured at; after a reboot (boot count
     * changed, or elapsedRealtime went backwards) the remaining time continues from the last checkpoint.
     */
    fun startLockout(durationMs: Long) {
        prefs.edit()
            .putLong(KEY_LOCKOUT_REMAINING, durationMs)
            .putLong(KEY_LOCKOUT_BASE, SystemClock.elapsedRealtime())
            .putInt(KEY_LOCKOUT_BOOT, bootCount())
            .remove(KEY_LOCKOUT_UNTIL)
            .commit()
    }

    /** Milliseconds of lockout left (0 when none); also checkpoints the remaining time for reboots. */
    fun lockoutRemaining(): Long {
        migrateWallClockLockout()
        val remaining = prefs.getLong(KEY_LOCKOUT_REMAINING, 0L)
        if (remaining <= 0L) return 0L
        val now = SystemClock.elapsedRealtime()
        val base = prefs.getLong(KEY_LOCKOUT_BASE, now)
        val rebooted = prefs.getInt(KEY_LOCKOUT_BOOT, -1) != bootCount() || now < base
        val left = if (rebooted) remaining else (remaining - (now - base)).coerceAtLeast(0L)
        val edit = prefs.edit()
        if (left <= 0L) edit.remove(KEY_LOCKOUT_REMAINING).remove(KEY_LOCKOUT_BASE).remove(KEY_LOCKOUT_BOOT)
        else edit.putLong(KEY_LOCKOUT_REMAINING, left).putLong(KEY_LOCKOUT_BASE, now).putInt(KEY_LOCKOUT_BOOT, bootCount())
        edit.apply()
        return left
    }

    /** Older versions stored the lockout end as wall-clock time; carry over what's left of it. */
    private fun migrateWallClockLockout() {
        if (!prefs.contains(KEY_LOCKOUT_UNTIL)) return
        val left = (prefs.getLong(KEY_LOCKOUT_UNTIL, 0L) - System.currentTimeMillis()).coerceIn(0L, 900_000L)
        prefs.edit().remove(KEY_LOCKOUT_UNTIL).apply()
        if (left > 0L) startLockout(left)
    }

    private fun bootCount(): Int =
        runCatching { android.provider.Settings.Global.getInt(appContext.contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(-1)

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

    private companion object {
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_LENGTH = "pin_length"
        const val KEY_BIOMETRIC = "biometric"
        const val KEY_SEAL_AGAIN = "seal_again"
        const val KEY_LOCK_AFTER = "lock_after"
        const val KEY_LOCK_TIMEOUT = "lock_timeout"
        const val KEY_HIDE = "hide_content"
        const val KEY_HIDE_SEPARATE = "hide_content_separate"
        const val KEY_HIDE_SCREENSHOTS = "hide_screenshots"
        const val KEY_HIDE_RECENTS = "hide_recents"
        const val KEY_FAILED = "pin_failed"
        const val KEY_LOCKOUT_UNTIL = "pin_lockout_until"
        const val KEY_LOCKOUT_REMAINING = "pin_lockout_remaining"
        const val KEY_LOCKOUT_BASE = "pin_lockout_base_elapsed"
        const val KEY_LOCKOUT_BOOT = "pin_lockout_boot"
    }
}
