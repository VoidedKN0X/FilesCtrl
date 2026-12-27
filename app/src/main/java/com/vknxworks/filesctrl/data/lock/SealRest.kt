package com.vknxworks.filesctrl.data.lock

/**
 * Gives saved passwords that were left without the app lock's key that key, for one file of them.
 * [stored] are the saved values as they are in it, null while it can't be read; [write] seals what isn't sealed and saves it.
 */
internal class SealRest(
    private val stored: () -> Collection<String>?,
    private val decrypt: (String) -> String?,
    private val write: () -> Boolean,
) {
    /** The last write didn't reach the disk: the values in memory may say more than what is saved. */
    private var unsaved = false

    /**
     * True only when every value is sealed and saved like that. One that the phone's secure storage doesn't open now may be
     * an unsealed one, so that isn't "all". Writes only when something really isn't sealed.
     */
    @Synchronized
    fun run(): Boolean {
        val bare = (stored() ?: return false).any { sealed(it) == false }
        if (bare || unsaved) {
            unsaved = !runCatching(write).getOrDefault(false)
            if (unsaved) return false
        }
        return stored()?.all { sealed(it) == true } == true
    }

    /** Null: can't be told. Nothing saved counts as sealed. */
    private fun sealed(value: String): Boolean? = if (value.isEmpty()) true else decrypt(value)?.let(LockVault::isSealed)
}
