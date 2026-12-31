package com.vknxworks.filesctrl.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.vknxworks.filesctrl.R

/** The whole number that was typed; null when [text] is empty, isn't one, or is outside [range]. */
internal fun typedNumber(text: String, range: IntRange): Int? =
    text.trim().takeIf { t -> t.all { it in '0'..'9' } }?.toIntOrNull()?.takeIf { it in range }

/** Something was typed that can't be used. It stays as typed and is marked: leaving out the point of 1.5 would make it 15. */
internal fun numberWrong(text: String, range: IntRange): Boolean = text.isNotBlank() && typedNumber(text, range) == null

internal enum class NumberFault { NOT_A_NUMBER, NOT_WHOLE, OUT_OF_RANGE }

internal fun numberFault(text: String, range: IntRange): NumberFault? {
    val t = text.trim()
    return when {
        !numberWrong(text, range) -> null
        t.all { it in '0'..'9' } -> NumberFault.OUT_OF_RANGE
        t.any { it in '0'..'9' } && t.all { it in '0'..'9' || it == '.' || it == ',' } -> NumberFault.NOT_WHOLE
        else -> NumberFault.NOT_A_NUMBER
    }
}

/** Under a marked number field: why it can't be used. */
internal fun numberNote(text: String, range: IntRange): (@Composable () -> Unit)? = when (numberFault(text, range)) {
    null -> null
    NumberFault.NOT_WHOLE -> ({ Text(stringResource(R.string.number_not_whole)) })
    NumberFault.NOT_A_NUMBER -> ({ Text(stringResource(R.string.number_not_a_number)) })
    NumberFault.OUT_OF_RANGE -> ({ Text(stringResource(R.string.number_from_to, range.first, range.last)) })
}
