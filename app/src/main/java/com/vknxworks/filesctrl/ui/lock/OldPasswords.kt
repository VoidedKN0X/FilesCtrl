package com.vknxworks.filesctrl.ui.lock

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R
import com.vknxworks.filesctrl.data.lock.LockVault
import com.vknxworks.filesctrl.data.lock.Locks
import com.vknxworks.filesctrl.ui.components.CtrlAlertDialog
import com.vknxworks.filesctrl.ui.components.CtrlButton
import com.vknxworks.filesctrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Passwords and SSH keys that a lock from before a reset still protects. They come back with that lock's PIN or
 * fingerprint once the phone can use its key again, are saved with the lock that counts now, and only then does the old
 * lock go.
 */
object OldPasswords {
    /** Something only an older lock opens is saved, so Settings offers to open it. */
    var waiting by mutableStateOf(false)
        private set

    /** The page is on top of the app. */
    var shown by mutableStateOf(false)

    /** Looks again, and clears up old locks nothing needs any more. Asks the secure hardware; off the main thread. */
    @Synchronized
    fun refresh() {
        val locks = App.locks
        // Only these can go below: one that is set aside while this looks isn't known to be empty.
        val before = locks.aside
        if (before.isEmpty()) {
            waiting = false
            return
        }
        // While FilesCtrl is locked it can't be told what is whose: nothing goes then.
        val servers = App.servers.sealedByOther() ?: return
        val sealed = servers || App.vaultPasswords.sealedByOther()
        if (!sealed && !mayHoldMore()) before.forEach { old -> runCatching { locks.drop(old) } }
        waiting = sealed && locks.aside.isNotEmpty()
    }

    private fun mayHoldMore() = App.servers.mayHoldMore() || App.vaultPasswords.mayHoldMore()

    /** [old] was just opened. False when it wasn't the lock of anything that is left. Throws when it can't be saved. */
    @Synchronized
    fun open(old: Locks.Aside): Boolean {
        try {
            val servers = App.servers.openWith(old.vault)
            val vaults = App.vaultPasswords.openWith(old.vault)
            // Saved and read back. The old lock stays only for what can't be looked at now.
            if (!mayHoldMore()) runCatching { App.locks.drop(old) }
            return servers || vaults
        } finally {
            old.vault.close()
            refresh()
        }
    }

    /** Your choice: what only the old locks open is forgotten for good. */
    @Synchronized
    fun delete() {
        App.servers.forgetSealedByOther()
        App.vaultPasswords.forgetSealedByOther()
        refresh()
    }
}

/** "Open old passwords", from Settings. */
@Composable
fun OldPasswordsScreen(onClose: () -> Unit) {
    val locks = App.locks.aside.asReversed()
    if (locks.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val activity = context.lockActivity() as? FragmentActivity
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(0) }
    val old = locks[index % locks.size]
    var typing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var error by remember(old.id) { mutableStateOf<String?>(null) }
    // Null while the phone is being asked.
    var key by remember(old.id) { mutableStateOf<LockVault.PinKey?>(null) }
    LaunchedEffect(old.id) { key = withContext(Dispatchers.Default) { old.vault.checkPinKey(startAgain = false) } }

    // The old lock is open: true when its passwords are back.
    suspend fun take() {
        busy = true
        val result = withContext(Dispatchers.IO) { runCatching { OldPasswords.open(old) } }
        busy = false
        typing = false
        when (result.getOrNull()) {
            true -> {
                Toast.makeText(context, R.string.old_passwords_back, Toast.LENGTH_LONG).show()
                if (!OldPasswords.waiting) onClose()
            }
            false -> error = context.getString(R.string.old_passwords_other)
            null -> error = context.getString(R.string.old_passwords_not_saved)
        }
    }

    if (typing) {
        PinSetupScreen(
            vault = old.vault,
            title = stringResource(R.string.old_passwords),
            intro = "",
            current = stringResource(R.string.old_passwords_enter),
            verifyCurrent = true,
            verifyOnly = true,
            cancellable = true,
            onDone = { take() },
            onCancel = { typing = false },
        )
        return
    }

    BackHandler { onClose() }
    val fingerprint = old.vault.biometricEnabled && biometricAvailable(context) && activity != null
    KeyLostScreen(
        title = stringResource(R.string.old_passwords),
        message = stringResource(R.string.old_passwords_body, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(old.at))) +
            when {
                key == LockVault.PinKey.Lost -> " " + stringResource(R.string.old_passwords_still_lost)
                // Its record couldn't be read before, and turns out to have no PIN.
                key != null && !old.vault.enabled -> " " + stringResource(R.string.old_passwords_no_pin)
                else -> ""
            },
        error = error,
    ) {
        CtrlButton(enabled = !busy && old.vault.enabled && key != null && key != LockVault.PinKey.Lost, onClick = { error = null; typing = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.old_passwords_pin))
        }
        if (fingerprint) TextButton(
            enabled = !busy,
            onClick = {
                error = null
                val cipher = runCatching { old.vault.biometricUnlockCipher() }.getOrNull()
                if (cipher == null) error = context.getString(R.string.old_passwords_fingerprint_failed)
                else runCatching {
                    showBiometricPrompt(activity!!, context.getString(R.string.old_passwords), cipher, onError = { error = it }) { unlocked ->
                        if (old.vault.unlockWithBiometric(unlocked)) scope.launch { take() }
                        else error = context.getString(R.string.old_passwords_fingerprint_failed)
                    }
                }.onFailure { error = context.getString(R.string.old_passwords_fingerprint_failed) }
            },
        ) { Text(stringResource(R.string.lock_use_fingerprint), color = CtrlColors.AccentText) }
        if (key == LockVault.PinKey.Lost) TextButton(
            enabled = !busy,
            onClick = {
                busy = true
                error = null
                scope.launch {
                    key = withContext(Dispatchers.Default) { old.vault.checkPinKey(startAgain = false) }
                    busy = false
                    if (key == LockVault.PinKey.Lost) error = context.getString(R.string.lock_key_still_lost)
                }
            },
        ) { Text(stringResource(R.string.lock_try_again), color = CtrlColors.AccentText) }
        if (locks.size > 1) TextButton(enabled = !busy, onClick = { index = (index + 1) % locks.size }) {
            Text(stringResource(R.string.old_passwords_next), color = CtrlColors.AccentText)
        }
        TextButton(enabled = !busy, onClick = { deleting = true }) { Text(stringResource(R.string.old_passwords_delete), color = CtrlColors.Error) }
        TextButton(onClick = onClose) { Text(stringResource(R.string.lock_cancel), color = CtrlColors.Muted) }
    }
    if (deleting) CtrlAlertDialog(
        sensitive = true,
        onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.old_passwords_delete_title)) },
        text = { Text(stringResource(R.string.old_passwords_delete_body)) },
        confirmButton = {
            TextButton(onClick = {
                deleting = false
                busy = true
                scope.launch {
                    val done = withContext(Dispatchers.IO) { runCatching { OldPasswords.delete() }.isSuccess }
                    busy = false
                    if (done) onClose() else error = context.getString(R.string.not_saved)
                }
            }) { Text(stringResource(R.string.old_passwords_delete_confirm), color = CtrlColors.Error) }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.lock_cancel)) } },
    )
}
