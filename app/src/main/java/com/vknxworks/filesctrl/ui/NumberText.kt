package com.vknxworks.filesctrl.ui

/** The whole number that was typed; null when [text] is empty, isn't one, or is outside [range]. */
internal fun typedNumber(text: String, range: IntRange): Int? =
    text.trim().takeIf { t -> t.all { it in '0'..'9' } }?.toIntOrNull()?.takeIf { it in range }

/** Something was typed that can't be used. It stays as typed and is marked: leaving out the point of 1.5 would make it 15. */
internal fun numberWrong(text: String, range: IntRange): Boolean = text.isNotBlank() && typedNumber(text, range) == null
