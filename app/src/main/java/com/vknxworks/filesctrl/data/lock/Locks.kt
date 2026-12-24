package com.vknxworks.filesctrl.data.lock

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vknxworks.filesctrl.data.crypto.PrefTexts
import com.vknxworks.filesctrl.data.crypto.Texts
import java.io.IOException

/**
 * Which lock counts, and which ones were set aside by a reset. Every change is one write, so a phone that stops anywhere
 * reads either the list from before or the one from after. Without anything of Android, so it can be tested on its own.
 */
class LockList(private val texts: Texts) {
    /** A lock that was set aside, and when. */
    data class Aside(val id: String, val at: Long)

    /** The lock that counts; [FIRST] until the first reset. */
    val current: String get() = texts.get(CURRENT) ?: FIRST

    /** Oldest first. */
    val aside: List<Aside>
        get() = texts.get(ASIDE).orEmpty().split(' ').mapNotNull { e ->
            e.split('@').takeIf { it.size == 2 }?.let { (id, at) -> at.toLongOrNull()?.let { t -> Aside(id, t) } }
        }

    /** A lock that was being made and never came into use. */
    val unfinished: String? get() = texts.get(MAKING)?.takeIf { it != current && aside.none { a -> a.id == it } }

    /** Written down before anything of lock [id] is made, so that what a stopped reset leaves can be found. */
    fun making(id: String) = put(mapOf(MAKING to id))

    /** From now on [id] counts, and the lock before it is set aside. All in one write. */
    fun switchTo(id: String, now: Long) =
        put(mapOf(CURRENT to id, ASIDE to text(aside + Aside(current, now)), MAKING to null))

    fun forget(id: String) = put(mapOf(ASIDE to text(aside.filter { it.id != id })))

    fun forgetUnfinished() = put(mapOf(MAKING to null))

    private fun text(list: List<Aside>) = list.joinToString(" ") { "${it.id}@${it.at}" }.ifEmpty { null }

    /** Throws when it isn't on the disk, and then it doesn't count in memory either. */
    private fun put(changes: Map<String, String?>) {
        val before = changes.mapValues { (k, _) -> texts.get(k) }
        if (texts.put(changes)) return
        texts.put(before)
        throw IOException("not saved")
    }

    companion object {
        const val FIRST = "first"
        private const val CURRENT = "current"
        private const val ASIDE = "aside"
        private const val MAKING = "making"
    }
}

/**
 * The app lock, and the locks a reset set aside. After a phone update that made the key behind the PIN useless, the lock
 * can be reset with the phone's own screen lock. The old lock then stays exactly where it is, with its own file, hardware
 * keys, fingerprint copy and count of wrong tries: a new one is made next to it, under names of its own. So passwords
 * and keys that only the old lock opens can still be opened when its key comes back.
 */
class Locks(private val context: Context, private val prefix: String) {
    class Aside(val id: String, val at: Long, val vault: LockVault)

    private val list = LockList(PrefTexts(context.getSharedPreferences("app_locks", Context.MODE_PRIVATE)))

    var current by mutableStateOf(vault(list.current))
        private set

    /** Oldest first. */
    var aside by mutableStateOf(list.aside.map { Aside(it.id, it.at, vault(it.id)) })
        private set

    private fun file(id: String) = "app_lock_vault_$id"
    private fun vault(id: String) =
        if (id == LockList.FIRST) LockVault(context, prefix) else LockVault(context, "${prefix}_$id", file(id))

    /**
     * Sets the lock that counts aside and puts a new one with [pin] in its place; the new one is open afterwards. The old
     * one counts until the new one is completely there. Slow; off the main thread. Throws, with the old lock still on,
     * when it can't be done.
     */
    @Synchronized
    fun replace(pin: String) = change { it.setUp(pin) }

    /** The lock goes off, but what it protected isn't all open: it is set aside instead of deleted. */
    @Synchronized
    fun turnOffKeeping() = change { }

    private fun change(prepare: (LockVault) -> Unit) {
        dropUnfinished()
        val now = System.currentTimeMillis()
        val taken = list.aside.map { it.id } + list.current
        val id = generateSequence(now) { it + 1 }.map(Long::toString).first { it !in taken }
        list.making(id)
        val next = vault(id)
        try {
            prepare(next)
            list.switchTo(id, now)
        } catch (e: Exception) {
            next.close()
            runCatching { dropUnfinished() }
            throw e
        }
        current.close()
        aside = list.aside.map { a -> aside.find { it.id == a.id } ?: Aside(a.id, a.at, current) }
        current = next
    }

    /** Only what a reset that stopped halfway was making: never the lock that counts, or one that is set aside. */
    private fun dropUnfinished() {
        val id = list.unfinished ?: return
        erase(id, vault(id))
        list.forgetUnfinished()
    }

    /** Deletes a lock that was set aside, with its keys. What only it opens can never be opened after this. */
    @Synchronized
    fun drop(old: Aside) {
        if (old.id == list.current) return
        erase(old.id, old.vault)
        list.forget(old.id)
        aside = aside.filter { it.id != old.id }
    }

    private fun erase(id: String, vault: LockVault) {
        vault.disable()
        if (id != LockList.FIRST) context.deleteSharedPreferences(file(id))
    }
}
