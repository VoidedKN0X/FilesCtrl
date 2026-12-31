package com.vknxworks.filesctrl.ui.lock

import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import com.vknxworks.filesctrl.data.lock.LockReset
import com.vknxworks.filesctrl.data.lock.LockVault
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.ui.pressScale
import com.vknxworks.filesctrl.ui.components.CtrlAlertDialog
import com.vknxworks.filesctrl.ui.components.CtrlButton
import com.vknxworks.filesctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import com.vknxworks.filesctrl.R

const val PIN_MIN = LockVault.PIN_MIN
const val PIN_MAX = LockVault.PIN_MAX

/** Old PINs (FilesCtrl 1.1.4 and older) could be 4 digits; they're accepted once, then a new one is chosen. */
const val LEGACY_PIN_MIN = 4

/** Only class-3 ("strong") biometrics — weak face unlock can be fooled by a photo. */
fun biometricAvailable(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

/** A PIN that's too easy to guess: one repeated digit, or a straight run up or down. */
fun obviousPin(pin: String): Boolean =
    pin.toSet().size == 1 || "01234567890123".contains(pin) || "98765432109876".contains(pin)

/** The fingerprint key of FilesCtrl 1.1.4 and older; deleted when the lock moves to the vault. */
fun clearLegacyBiometricKey() {
    runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("filesctrl_biometric_unlock") }
}

/**
 * The fingerprint prompt that is open right now, if any. Some phones drop a prompt without ever answering
 * (for example one asked for while the app was still coming back on screen). Asking again always replaces
 * it and late answers from a replaced prompt are ignored, so such a prompt can never block fingerprint
 * unlock until the app is closed.
 */
private object OpenPrompt {
    var signal: CancellationSignal? = null
    var generation = 0
}

/**
 * Shows the fingerprint prompt for [cipher], a vault Keystore key that only works right after a strong match.
 * [onSuccess] gets the unlocked cipher, so a hooked "success" callback alone can't open the app.
 * Asking while another prompt is still marked as open replaces that one.
 */
fun showBiometricPrompt(
    activity: FragmentActivity,
    title: String,
    cipher: Cipher,
    subtitle: String? = null,
    onError: (String?) -> Unit = {},
    onSuccess: (Cipher) -> Unit,
) {
    // Replaces a prompt that is still marked as open; its late answer (if any) is ignored below.
    OpenPrompt.signal?.let { runCatching { it.cancel() } }
    val generation = ++OpenPrompt.generation
    val signal = CancellationSignal()
    OpenPrompt.signal = signal
    // True once, and only for the newest prompt.
    fun finish(): Boolean {
        if (generation != OpenPrompt.generation || OpenPrompt.signal !== signal) return false
        OpenPrompt.signal = null
        return true
    }
    try {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButton(activity.getString(R.string.lock_use_pin), activity.mainExecutor) { _, _ ->
                if (finish()) onError(null)
            }
            .build()
        prompt.authenticate(
            BiometricPrompt.CryptoObject(cipher),
            signal,
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (!finish()) return
                    val c = result.cryptoObject?.cipher
                    if (c != null) onSuccess(c) else onError(activity.getString(R.string.lock_fingerprint_failed))
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (!finish()) return
                    val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    onError(if (cancelled) null else errString.toString())
                }
            },
        )
    } catch (e: Exception) {
        finish()
        throw e
    }
}

/** The phone has a screen lock (PIN, pattern or password) that can confirm it's the owner. */
fun screenLockSet(context: Context): Boolean = runCatching {
    context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
}.getOrDefault(true)

/**
 * The phone's own screen lock (or a strong fingerprint). Only used for "Forgot PIN?", so that resetting the
 * app lock isn't open to anyone who picks up the unlocked phone. [onResult] gets null when confirmed, or an
 * error message; cancelling calls [onCancel] instead. Replaces a prompt that is still marked as open.
 */
fun screenLockAuthenticate(activity: android.app.Activity, onCancel: () -> Unit, onResult: (String?) -> Unit) {
    OpenPrompt.signal?.let { runCatching { it.cancel() } }
    val generation = ++OpenPrompt.generation
    val signal = CancellationSignal()
    OpenPrompt.signal = signal
    fun finish(): Boolean {
        if (generation != OpenPrompt.generation || OpenPrompt.signal !== signal) return false
        OpenPrompt.signal = null
        return true
    }
    try {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(activity.getString(R.string.lock_reset_prompt_title))
            .setSubtitle(activity.getString(R.string.lock_reset_prompt_subtitle))
            .setAllowedAuthenticators(
                android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(signal, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (finish()) onResult(null)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (!finish()) return
                val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                if (cancelled) onCancel() else onResult(errString.toString())
            }
        })
    } catch (e: Exception) {
        if (finish()) onResult(activity.getString(R.string.lock_reset_prompt_failed))
    }
}

/**
 * "Reset" in the "Forgot PIN?" dialog: with a screen lock on the phone, only after the phone's owner confirmed
 * with it; without one, right away (as before). An error from the prompt is shown as a toast.
 */
fun confirmAndResetLock(context: Context) {
    if (!screenLockSet(context)) {
        resetLock()
        return
    }
    val a = context.lockActivity() ?: return
    if (a.isFinishing || a.isDestroyed) return
    screenLockAuthenticate(a, onCancel = {}) { error ->
        if (error == null) resetLock() else android.widget.Toast.makeText(a, error, android.widget.Toast.LENGTH_LONG).show()
    }
}

/**
 * Waits until the app is really back on screen: resumed, with its window focused. A fingerprint prompt asked
 * for earlier (while the app is still coming back from the background) is dropped by the system, on some
 * phones without any answer, which used to leave fingerprint unlock not working until the app was closed.
 */
suspend fun awaitOnScreen(lifecycle: Lifecycle, windowInfo: WindowInfo) {
    lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
    snapshotFlow { windowInfo.isWindowFocused }.first { it }
}

/**
 * Whether FilesCtrl is unlocked, for the whole app (file browser, text editor, the file picker's view of your
 * servers). A fresh process always starts locked. Locking wipes the vault key and every saved password from memory.
 */
object AppLockState {
    var unlocked by mutableStateOf(false)
        private set

    /** Goes up on every lock, so the lock screen offers the fingerprint once per lock. */
    var lockCount by mutableIntStateOf(0)
        private set

    /**
     * Goes up every time you come back to the app after really leaving it, so the lock screen offers the
     * fingerprint again on every return, not just once per lock.
     */
    var returns by mutableIntStateOf(0)
        private set

    /** Unlocked with an old (FilesCtrl 1.1.4) PIN that's too short or too easy: a new PIN must be chosen now. */
    var mustChoosePin by mutableStateOf(false)

    enum class Renew {
        /** The fingerprint opened the lock: same key, new PIN, nothing is lost. */
        FINGERPRINT,

        /** The phone's owner confirmed a reset of the lock: a new lock, and the old one is set aside. */
        RESET,
    }

    /** The key behind the PIN was lost: a PIN has to be chosen before FilesCtrl shows anything. It stays locked until then. */
    var renewing by mutableStateOf<Renew?>(null)

    /** The app lock is on (a PIN is set, old or new). */
    val enabled: Boolean get() = App.vault.enabled || App.lock.pinSet

    private val handler = Handler(Looper.getMainLooper())
    private val lockTask = Runnable { lock() }
    private var backgroundAt = 0L
    private var exemptTrip = false
    private var expectReturnAt = 0L

    /**
     * FilesCtrl itself is opening another app (open with…, share, a file or folder picker, importing a key).
     * Leaving for it doesn't lock right away, so a video keeps streaming from your server and you're not asked
     * again when you come back. Coming back after more than 5 minutes (or the chosen time, if longer) still locks.
     */
    fun expectReturn() { expectReturnAt = SystemClock.elapsedRealtime() }

    fun onBackground() {
        handler.removeCallbacks(lockTask)
        // Left without choosing a PIN: closed again, and the fingerprint opens it next time as well.
        if (renewing != null) stopRenewing()
        val now = SystemClock.elapsedRealtime()
        exemptTrip = expectReturnAt > 0 && now - expectReturnAt < 5_000
        expectReturnAt = 0L
        backgroundAt = now
        com.vknxworks.filesctrl.VaultLocker.onBackground(exemptTrip)
        if (!enabled || !unlocked) return
        val timeout = App.lock.lockTimeoutSeconds
        if (exemptTrip || timeout < 0) return
        // Locks while in the background, so the key isn't kept in memory longer than chosen.
        if (timeout == 0) lock() else handler.postDelayed(lockTask, timeout * 1000L)
    }

    fun onForeground() {
        handler.removeCallbacks(lockTask)
        com.vknxworks.filesctrl.VaultLocker.onForeground()
        val since = backgroundAt
        backgroundAt = 0L
        if (since > 0) returns++
        if (!enabled || !unlocked || since == 0L) return
        val timeout = App.lock.lockTimeoutSeconds
        if (timeout < 0) return
        val limit = if (exemptTrip) maxOf(timeout, EXEMPT_TRIP_SECONDS) else timeout
        if (SystemClock.elapsedRealtime() - since >= limit * 1000L) lock()
    }

    fun lock() {
        handler.removeCallbacks(lockTask)
        if (!enabled || !unlocked) return
        unlocked = false
        mustChoosePin = false
        PinRequests.request = null
        OldPasswords.shown = false
        lockCount++
        App.onLocked()
    }

    /** Back to the lock screen, with the vault closed. */
    fun stopRenewing() {
        renewing = null
        lockCount++
        App.onLocked()
    }

    fun markUnlocked() {
        renewing = null
        backgroundAt = 0L
        unlocked = true
    }

    private const val EXEMPT_TRIP_SECONDS = 300
}

/** Lock screen state for one activity. The locked/unlocked state itself is [AppLockState], shared by the app. */
class AppLockViewModel : ViewModel() {
    val settings = App.lock
    val vault get() = App.vault

    val locked: Boolean get() = AppLockState.enabled && !AppLockState.unlocked
    /** A string resource: why the last try didn't unlock. */
    var pinError by mutableStateOf<Int?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var lockoutRemaining by mutableLongStateOf(0L)
        private set

    /** The key behind the PIN can't be used, so no PIN opens this lock; what FilesCtrl keeps is still there. */
    var keyLost by mutableStateOf(vault.enabled && vault.pinKeyLost)
        private set
    /** "Enter the PIN anyway" on the page about the lost key. */
    var tryPin by mutableStateOf(false)

    /** Asks the secure hardware itself, before any PIN: a phone update can make the key behind it useless. */
    suspend fun checkKey(): Boolean {
        withContext(Dispatchers.Default) { App.locks.reload() }
        keyLost = vault.enabled && withContext(Dispatchers.Default) { vault.checkPinKey() } == LockVault.PinKey.Lost
        return keyLost
    }

    private var ticker: kotlinx.coroutines.Job? = null

    init { refreshLockout() }

    /** Digits that complete the PIN, so it's checked without pressing OK. 0 = unknown. */
    val pinLength: Int get() = if (vault.enabled) vault.pinLength else settings.pinLength

    /** The fingerprint can be used now (strong sensor, turned on, PIN not due after a restart or 72 hours). */
    fun fingerprintReady(context: Context) = vault.biometricEnabled && !vault.pinRequired() && biometricAvailable(context)

    /** Typing again clears "Wrong PIN". */
    fun clearError() {
        pinError = null
    }

    fun unlocked() {
        pinError = null
        keyLost = false
        AppLockState.markUnlocked()
        App.onUnlocked()
    }

    fun submitPin(pin: String, onWrong: () -> Unit) {
        if (checking || currentLockout() > 0) return
        checking = true
        viewModelScope.launch {
            // Slow on purpose (it makes guessing slow too), so off the main thread.
            val result = withContext(Dispatchers.Default) {
                if (vault.enabled) vault.unlockWithPin(pin) else if (checkLegacy(pin)) LockVault.PinResult.Ok else LockVault.PinResult.Wrong
            }
            checking = false
            if (result == LockVault.PinResult.Ok) { unlocked(); return@launch }
            // Not the PIN's fault when the key behind it is lost or doesn't answer.
            if (checkKey()) tryPin = false
            refreshLockout()
            pinError = if (keyLost) null else if (result == LockVault.PinResult.NotTried) R.string.lock_no_answer else R.string.lock_wrong_pin
            onWrong()
        }
    }

    /**
     * The PIN of FilesCtrl 1.1.4 and older. When it's right, the lock moves to the vault: with a strong enough
     * PIN right away; otherwise the app opens once and asks for a new PIN of at least $PIN_MIN digits.
     */
    private fun checkLegacy(pin: String): Boolean {
        val fails = settings.failedAttempts + 1
        settings.failedAttempts = fails
        if (!settings.checkPin(pin)) {
            if (fails >= MAX_TRIES) {
                val wait = (30_000L shl ((fails - MAX_TRIES) / MAX_TRIES).coerceAtMost(5)).coerceAtMost(900_000L)
                settings.startLockout(wait)
            }
            return false
        }
        settings.failedAttempts = 0
        if (pin.length >= PIN_MIN && !obviousPin(pin)) migrate(pin) else AppLockState.mustChoosePin = true
        return true
    }

    private fun currentLockout(): Long = if (vault.enabled) vault.lockoutRemaining() else settings.lockoutRemaining()

    // Uses the monotonic clock, so changing the phone's time can't end it.
    private fun refreshLockout() {
        lockoutRemaining = currentLockout()
        if (lockoutRemaining <= 0 || ticker?.isActive == true) return
        ticker = viewModelScope.launch {
            while (true) {
                val left = currentLockout()
                lockoutRemaining = left
                if (left <= 0) break
                delay(500)
            }
        }
    }

    private companion object { const val MAX_TRIES = 5 }
}

/**
 * Turns the lock on with [pin] (or moves an old lock to it): makes the vault, encrypts the saved passwords with it,
 * and deletes the old PIN hash and fingerprint key. Slow; call off the main thread.
 */
fun migrate(pin: String): Unit = synchronized(Sealing) {
    App.lock.markSealAgain(true)
    App.vault.setUp(pin)
    sealEverything()
    if (App.lock.pinSet) App.lock.clearPin()
    clearLegacyBiometricKey()
}

/** One at a time: turning the lock on, turning it off, and [sealWhatIsLeft]. */
private object Sealing

/** The mark goes only when really everything is sealed and saved. Otherwise the next unlock tries again. */
private fun sealEverything() {
    val servers = App.servers.sealAll()
    val vaults = App.vaultPasswords.sealAll()
    if (servers && vaults && App.vault.isOpen) App.lock.markSealAgain(false)
}

/** The app is unlocked: what a change of the lock that was cut off left without its key gets it now. */
fun sealWhatIsLeft() = synchronized(Sealing) {
    if (App.lock.sealAgain && App.vault.enabled && App.vault.isOpen) runCatching { sealEverything() }
}

/** Turns the lock off (the PIN was just confirmed): saved passwords go back to Keystore-only encryption. */
fun disableLock(): Unit = synchronized(Sealing) {
    App.vaultPasswords.checkUnsealable()
    // Locked since the PIN was checked: what is still sealed couldn't be opened, and would be lost with the lock.
    if (!App.vault.isOpen) throw com.vknxworks.filesctrl.data.lock.LockStillOnException()
    // Without the mark, a change that is cut off would never be finished.
    if (!App.lock.markSealAgain(true)) throw com.vknxworks.filesctrl.data.lock.LockStillOnException()
    try {
        // In one go: a connection may have learned a server's key just now, or a password may be saved.
        App.servers.alone {
            App.vaultPasswords.alone {
                App.servers.unsealAll()
                App.vaultPasswords.unsealAll()
                if (!App.vault.isOpen) throw com.vknxworks.filesctrl.data.lock.LockStillOnException()
                // Passwords in a list that was kept aside still need this lock's key.
                if (App.servers.hasAside()) App.locks.turnOffKeeping() else App.locks.turnOff()
            }
        }
    } catch (e: Exception) {
        // Still on: sealed again at once, or at the next unlock.
        runCatching { sealEverything() }
        throw e
    }
    App.lock.markSealAgain(false)
    if (App.lock.pinSet) App.lock.clearPin()
    clearLegacyBiometricKey()
}

/**
 * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so everything FilesCtrl keeps
 * in its own storage (network locations, passwords, keys, bookmarks, settings) is erased with it: Android does that in
 * one go and closes the app. Files on the phone, in vaults and on servers are never touched.
 * Written down first and finished at the next start when it is cut off ([LockReset]).
 */
fun resetLock() {
    App.scope.launch {
        // Not written down: [LockReset.run] tries once more and says so.
        runCatching { App.vault.startReset(LockReset.ERASE) }
        runCatching { App.vfs.closeAll() }
        val ok = LockReset.run(App.vault, LockReset.ERASE, eraseAll = { LockReset.eraseApp(App.context) }) { error("FilesCtrl erases everything") }
        if (!ok) LockReset.tellFailed(App.context)
    }
}

/** At the start, before anything is shown: finishes a reset that was cut off. */
fun finishReset() {
    if (App.vault.unfinishedReset != null) resetLock()
}

/** The lock screen: PIN pad, fingerprint, and "Forgot PIN?" (the same look and flow as every Ctrl app). */
@Composable
fun LockScreen(vm: AppLockViewModel, onForgot: () -> Unit) {
    val renew = AppLockState.renewing
    if (renew != null) {
        PinSetupScreen(
            vault = vm.vault,
            title = stringResource(R.string.lock_renew_title),
            intro = stringResource(if (renew == AppLockState.Renew.RESET) R.string.lock_renew_intro_reset else R.string.lock_renew_intro, PIN_MIN),
            verifyCurrent = false,
            cancellable = false,
            onDone = { pin ->
                withContext(Dispatchers.Default) {
                    if (renew == AppLockState.Renew.RESET) App.locks.replace(pin)
                    // Same key, new PIN: the saved passwords stay, and so does fingerprint unlock.
                    else check(vm.vault.changePin(pin)) { "locked" }
                }
                // Locked while the PIN was being saved: the new PIN counts, and it is asked for now.
                if (vm.vault.isOpen) vm.unlocked() else AppLockState.stopRenewing()
            },
            onCancel = {},
        )
        return
    }
    val context = LocalContext.current
    // The lock is drawn in its own window (a dialog), whose context wraps the activity.
    val activity = remember(context) { context.lockActivity() as? FragmentActivity }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }
    var pin by remember { mutableStateOf("") }
    val canBio = remember(AppLockState.lockCount, AppLockState.returns) { vm.fingerprintReady(context) } && activity != null
    var bioMessage by remember { mutableStateOf<String?>(null) }
    // The fingerprint was asked for and can't open it either.
    var fingerprintFailed by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    val legacy = !vm.vault.enabled

    val askBiometric: () -> Unit = {
        val cipher = runCatching { vm.vault.biometricUnlockCipher() }.getOrNull()
        if (cipher == null) {
            bioMessage = when {
                vm.vault.fingerprintsChanged -> context.getString(if (vm.keyLost) R.string.lock_lost_fingerprint_changed else R.string.lock_fingerprint_changed)
                vm.keyLost -> context.getString(R.string.lock_lost_fingerprint_failed)
                else -> null
            }
            if (vm.keyLost) fingerprintFailed = true
        } else if (activity != null && !activity.isFinishing && !activity.isDestroyed) runCatching {
            showBiometricPrompt(activity, context.getString(R.string.lock_fingerprint_title), cipher, subtitle = context.getString(R.string.lock_fingerprint_subtitle), onError = { bioMessage = it }) { unlockedCipher ->
                when {
                    !vm.vault.unlockWithBiometric(unlockedCipher) -> {
                        bioMessage = context.getString(if (vm.keyLost) R.string.lock_lost_fingerprint_failed else R.string.lock_fingerprint_failed)
                        if (vm.keyLost) fingerprintFailed = true
                    }
                    vm.keyLost -> AppLockState.renewing = AppLockState.Renew.FINGERPRINT
                    else -> vm.unlocked()
                }
            }
        }.onFailure { bioMessage = context.getString(R.string.lock_fingerprint_failed) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The lock window's own focus (it's a dialog): the prompt waits until it's really on screen.
    val windowInfo = LocalWindowInfo.current
    // Offered on every lock and every time you come back to the lock screen, once the app is really on screen.
    LaunchedEffect(AppLockState.lockCount, AppLockState.returns) {
        if (vm.checkKey() || !canBio) return@LaunchedEffect
        awaitOnScreen(lifecycle, windowInfo)
        // Unlocked meanwhile in the other window (the editor and the browser each have a lock screen).
        if (vm.locked) askBiometric()
    }
    // Back leaves the app rather than revealing anything underneath.
    BackHandler { activity?.moveTaskToBack(true) }

    val wrong: () -> Unit = {
        pin = ""
        scope.shakePin(shake, haptics)
    }
    val min = if (legacy) LEGACY_PIN_MIN else PIN_MIN

    if (vm.keyLost && !vm.tryPin) {
        val fingerprint = vm.vault.biometricEnabled && biometricAvailable(context) && activity != null
        val ownerKnown = remember(AppLockState.returns) { screenLockSet(context) }
        KeyLostScreen(
            title = stringResource(R.string.lock_short_title),
            message = stringResource(R.string.lock_key_lost) + " " +
                stringResource(
                    when {
                        fingerprint && !fingerprintFailed -> R.string.lock_key_lost_fingerprint
                        ownerKnown -> R.string.lock_key_lost_reset
                        else -> R.string.lock_key_lost_forgot
                    },
                ),
            error = bioMessage,
        ) {
            if (fingerprint) CtrlButton(onClick = { bioMessage = null; askBiometric() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lock_use_fingerprint))
            }
            TextButton(
                enabled = !asking,
                onClick = {
                    asking = true
                    bioMessage = null
                    scope.launch {
                        val lost = vm.checkKey()
                        asking = false
                        if (lost) bioMessage = context.getString(R.string.lock_key_still_lost)
                    }
                },
            ) { Text(stringResource(R.string.lock_try_again), color = CtrlColors.AccentText) }
            TextButton(onClick = { bioMessage = null; vm.clearError(); vm.tryPin = true }) { Text(stringResource(R.string.lock_try_pin), color = CtrlColors.AccentText) }
            // Only when the fingerprint doesn't do. Without a screen lock on the phone nobody can confirm a reset, and
            // then only erasing what FilesCtrl keeps is left.
            if (!fingerprint || fingerprintFailed) {
                if (ownerKnown) TextButton(onClick = { bioMessage = null; resetting = true }) { Text(stringResource(R.string.lock_reset_keep), color = CtrlColors.Muted) }
                else LockScreenButtons(onForgot = onForgot)
            }
        }
        if (resetting) CtrlAlertDialog(
            sensitive = true,
            lockDialog = true,
            onDismissRequest = { resetting = false },
            title = { Text(stringResource(R.string.lock_reset_keep)) },
            text = { Text(stringResource(R.string.lock_reset_keep_body), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = {
                    resetting = false
                    // Only the phone's owner may do this. The screen lock may have been taken off meanwhile.
                    if (activity != null && !activity.isFinishing && !activity.isDestroyed && screenLockSet(context)) {
                        screenLockAuthenticate(activity, onCancel = {}) { error ->
                            if (error == null) AppLockState.renewing = AppLockState.Renew.RESET else bioMessage = error
                        }
                    }
                }) { Text(stringResource(R.string.lock_reset_keep_confirm)) }
            },
            dismissButton = { TextButton(onClick = { resetting = false }) { Text(stringResource(R.string.lock_cancel)) } },
        )
        return
    }

    PinPadScreen(
        title = stringResource(R.string.lock_short_title),
        message = when {
            vm.lockoutRemaining > 0 -> lockoutText(vm.lockoutRemaining)
            vm.pinError != null -> stringResource(vm.pinError!!)
            bioMessage != null -> bioMessage!!
            legacy -> stringResource(R.string.lock_legacy_pin)
            vm.vault.biometricEnabled && vm.vault.pinRequired() -> stringResource(R.string.lock_pin_due)
            else -> stringResource(R.string.lock_enter_pin)
        },
        isError = vm.pinError != null || vm.lockoutRemaining > 0 || bioMessage != null,
        pin = pin,
        shake = shake.value,
        checking = vm.checking,
        enabled = vm.lockoutRemaining == 0L && !vm.checking,
        onDigit = { d ->
            if (pin.length < PIN_MAX) {
                bioMessage = null
                vm.clearError()
                pin += d
                if (pin.length == vm.pinLength) vm.submitPin(pin, wrong)
            }
        },
        onBackspace = { pin = pin.dropLast(1) },
        onConfirm = { if (pin.length >= min) vm.submitPin(pin, wrong) },
        showConfirm = pin.length >= min && pin.length != vm.pinLength,
        minDots = if (legacy) maxOf(min, vm.pinLength) else PIN_MIN,
        onFingerprint = if (canBio) askBiometric else null,
        bottom = {
            // With the PIN's key lost, "Forgot PIN?" would erase what can still be kept.
            if (vm.keyLost) TextButton(onClick = { bioMessage = null; vm.clearError(); vm.tryPin = false }) { Text(stringResource(R.string.lock_cancel), color = CtrlColors.Muted) }
            else LockScreenButtons(onForgot = onForgot)
        },
    )
}

/** After unlocking with an old PIN that's too short or too easy: choose a new one (twice) before the app opens. */
@Composable
fun ChooseNewPinScreen() {
    PinSetupScreen(
        vault = App.vault,
        title = stringResource(R.string.lock_choose_title),
        intro = stringResource(R.string.lock_migrate_intro, PIN_MIN),
        verifyCurrent = false,
        cancellable = false,
        onDone = { pin ->
            withContext(Dispatchers.Default) { migrate(pin) }
            AppLockState.mustChoosePin = false
        },
        onCancel = {},
    )
}

/** Turning the lock on or off, or changing the PIN, from Settings: a PIN screen on top of the app. */
@Composable
fun PinRequestScreen(request: PinRequest) {
    val vault = App.vault
    val done = { PinRequests.request = null }
    when (request) {
        PinRequest.ENABLE -> PinSetupScreen(
            vault = vault,
            title = stringResource(R.string.lock_choose_title),
            intro = stringResource(R.string.lock_choose_intro, PIN_MIN),
            verifyCurrent = false,
            cancellable = true,
            onDone = { pin ->
                // Unlocked first, so the lock screen doesn't flash up while the new lock is saved.
                AppLockState.markUnlocked()
                withContext(Dispatchers.Default) { migrate(pin) }
                done()
            },
            onCancel = done,
        )
        PinRequest.CHANGE -> PinSetupScreen(
            vault = vault,
            title = stringResource(R.string.lock_change_title),
            intro = stringResource(R.string.lock_change_intro, PIN_MIN),
            verifyCurrent = true,
            cancellable = true,
            // Same key, new PIN: fingerprint unlock keeps working.
            onDone = { pin -> withContext(Dispatchers.Default) { check(vault.changePin(pin)) }; done() },
            onCancel = done,
        )
        PinRequest.DISABLE -> PinSetupScreen(
            vault = vault,
            title = stringResource(R.string.lock_disable_title),
            intro = stringResource(R.string.lock_disable_intro),
            verifyCurrent = true,
            verifyOnly = true,
            cancellable = true,
            onDone = {
                // While a saved password can't be opened, the lock stays: turning it off would lose that password.
                val failed = withContext(Dispatchers.Default) { runCatching { disableLock() }.exceptionOrNull() }
                val why = App.str(R.string.lock_off_not_now).takeIf { it == failed?.message } ?: App.str(R.string.lock_off_failed)
                if (failed != null) android.widget.Toast.makeText(App.context, why, android.widget.Toast.LENGTH_LONG).show()
                done()
            },
            onCancel = done,
        )
        // With the PIN first: an app left open must not let somebody else's finger in for good.
        PinRequest.FINGERPRINT -> {
            val context = LocalContext.current
            val texts = LocalResources.current
            val activity = context.lockActivity() as? FragmentActivity
            PinSetupScreen(
                vault = vault,
                title = stringResource(R.string.lock_fingerprint_enable_title),
                intro = "",
                verifyCurrent = true,
                verifyOnly = true,
                cancellable = true,
                checkPin = vault::allowFingerprint,
                failed = R.string.lock_fingerprint_setup_failed,
                onDone = {
                    // A fresh key each time, bound to the fingerprints the phone knows now.
                    val cipher = checkNotNull(withContext(Dispatchers.Default) { vault.biometricEnrolCipher() })
                    showBiometricPrompt(
                        checkNotNull(activity), texts.getString(R.string.lock_fingerprint_enable_title), cipher, texts.getString(R.string.lock_fingerprint_enable_subtitle),
                        onError = { if (it != null) android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() },
                    ) { unlocked ->
                        if (!vault.finishBiometricEnrol(unlocked)) android.widget.Toast.makeText(context, R.string.lock_fingerprint_setup_failed, android.widget.Toast.LENGTH_SHORT).show()
                    }
                    done()
                },
                onCancel = done,
            )
        }
    }
}

/** The lock screen in a full-screen window of its own, so dialogs, menus and sheets that were open can't show above it. */
@Composable
fun LockWindow(content: @Composable () -> Unit) {
    // Opaque cover in the app's own window (also behind the system bars).
    Surface(Modifier.fillMaxSize().clearAndSetSemantics { }, color = com.vknxworks.filesctrl.ui.theme.CtrlColors.Background) {}
    // Locking as the app closes (Back on the first screen, swiped away, "lock immediately") recomposes on an
    // activity that's already finishing: a new window there crashes. The cover above is enough then, and the
    // next start opens locked anyway.
    val activity = LocalContext.current.lockActivity()
    if (activity != null && (activity.isFinishing || activity.isDestroyed)) return
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            // Its own window, so it needs its own FLAG_SECURE: never in screenshots or recordings.
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn,
        ),
    ) { content() }
}

/** Screens that must never be captured (server passwords, the lock screen, PIN screens) bump [active] while shown. */
object SecureScreens {
    var active by mutableIntStateOf(0)
}

/** Keeps FLAG_SECURE on while the calling screen is showing, whatever "Hide in screenshots and recent apps" says. */
@Composable
fun SecureWindow() {
    androidx.compose.runtime.DisposableEffect(Unit) {
        SecureScreens.active++
        onDispose { SecureScreens.active-- }
    }
}

/**
 * The lock and PIN screens are always kept out of screenshots, recordings and casting. Other apps' floating
 * windows are hidden over them and they are hidden from apps that misuse accessibility (screen readers still work).
 */
@Composable
internal fun KeepOutOfScreenshots() {
    SecureWindow()
    SensitiveWindowEffect(sensitiveData = true)
}
