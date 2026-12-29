package com.vknxworks.filesctrl.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.vknxworks.filesctrl.R
import com.vknxworks.filesctrl.ui.components.CtrlAlertDialog
import java.io.IOException
import kotlinx.coroutines.launch

/**
 * Says that the settings can't be read, once per start and when a change was refused. Put it where the app is unlocked,
 * never over the lock page: starting over turns "Hide in screenshots" and the like off. [tryAgain]: true when they are
 * there. [startOver] throws an IOException when it didn't work.
 */
@Composable
fun SettingsNotice(onDismiss: () -> Unit, tryAgain: suspend () -> Boolean, startOver: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun run(action: suspend () -> Boolean) {
        busy = true
        failed = false
        scope.launch {
            try {
                failed = !action()
            } catch (_: IOException) {
                failed = true
            } finally {
                busy = false
            }
        }
    }

    CtrlAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (sure) R.string.settings_unreadable_sure else R.string.settings_unreadable)) },
        text = {
            val body = stringResource(if (sure) R.string.settings_unreadable_sure_body else R.string.settings_unreadable_body)
            val still = stringResource(if (sure) R.string.settings_unreadable_failed else R.string.settings_unreadable_still)
            Text(if (failed) "$body\n\n$still" else body, Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            if (sure) {
                TextButton({ run { startOver(); true } }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_start_over)) }
            } else {
                TextButton({ run { tryAgain() } }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_try_again)) }
            }
        },
        dismissButton = {
            if (sure) {
                TextButton({ sure = false; failed = false }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_back)) }
            } else {
                TextButton({ sure = true; failed = false }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_start_over)) }
            }
        },
    )
}
