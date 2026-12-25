package com.vknxworks.filesctrl.data

import android.content.SharedPreferences

/**
 * Runs [remove], which deletes texts whose name starts with [prefix]. When it says false, they are still on the phone, and
 * they are put back here too: otherwise they would only seem gone until the next start, a second try would find nothing left
 * to delete, and the next save of something else would take them away after all.
 */
internal fun SharedPreferences.goneOrAsBefore(prefix: String, remove: () -> Boolean): Boolean {
    val before = all.filterKeys { it.startsWith(prefix) }
    if (remove()) return true
    val back = edit()
    before.forEach { (name, text) -> if (text is String) back.putString(name, text) }
    // Usually this can't be saved either. It counts from now on, and goes along with the next save.
    back.commit()
    return false
}
