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
class LockList(private val texts: Texts, private val found: () -> Found = { Found(FIRST, emptyList()) }) {
    /** A lock that was set aside, and when. */
    data class Aside(val id: String, val at: Long)

    /** Which locks there are by their own files, for when the list can't be read. */
    data class Found(val current: String, val aside: List<Aside>)

    /** The list can't be read. That is neither "only the first lock" nor "no lock": [found] says what there is. */
    private var lost: Found? = if (texts.damaged) found() else null
    private val isLost get() = texts.damaged

    /** The lock that counts; [FIRST] until the first reset. */
    val current: String get() = lost?.takeIf { isLost }?.current ?: texts.get(CURRENT) ?: FIRST

    /** Oldest first. */
    val aside: List<Aside>
        get() = lost?.takeIf { isLost }?.aside ?: texts.get(ASIDE).orEmpty().split(' ').mapNotNull { e ->
            e.split('@').takeIf { it.size == 2 }?.let { (id, at) -> at.toLongOrNull()?.let { t -> Aside(id, t) } }
        }

    /** A lock that was being made and never came into use. */
    val unfinished: String? get() = texts.get(MAKING)?.takeIf { it != current && aside.none { a -> a.id == it } }

    /**
     * After the lock that counts was opened, or the phone's owner chose to reset it: the list is written again as it was
     * found, and what couldn't be read is put aside. Throws when that didn't work.
     */
    fun settle() {
        if (!isLost) return
        val now = Found(current, aside)
        if (!texts.startNew()) throw IOException("not saved")
        put(mapOf(CURRENT to now.current.takeIf { it != FIRST }, ASIDE to text(now.aside)))
    }

    /** Looks again while the list can't be read. True when there is something now. */
    fun reload(): Boolean {
        if (!texts.reload()) return false
        lost = null
        return true
    }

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

        /**
         * The newest lock with a PIN counts, or the newest place where the lock was turned off ([isOff]) when that is newer
         * still. One without either is what a reset that stopped halfway left. The others with a PIN count as set aside, each at the moment the next one was made (that is its name).
         */
        fun find(ids: Set<String>, isOff: (String) -> Boolean = { false }, hasPin: (String) -> Boolean): Found {
            val locks = ids.filter { it == FIRST || it.toLongOrNull() != null }.sortedBy { if (it == FIRST) 0L else it.toLong() }.filter { hasPin(it) || isOff(it) }
            // One that is off and not the newest was used again since, or is nothing.
            val kept = locks.filterIndexed { i, id -> i == locks.lastIndex || hasPin(id) }
            return Found(kept.lastOrNull() ?: FIRST, kept.zipWithNext { a, b -> Aside(a, b.toLong()) })
        }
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

    private val list = LockList(PrefTexts(TwicePrefs.of(context, "app_locks"))) {
        LockList.find(ids(), { TwicePrefs.of(context, file(it)).getBoolean(K_OFF, false) }) { vault(it).enabled }
    }

    /** Every lock that has a file, also one that couldn't be read and was put aside. */
    private fun ids(): Set<String> =
        listOf(java.io.File(context.dataDir, "shared_prefs"), context.noBackupFilesDir).flatMap { it.list().orEmpty().toList() }
            .mapNotNull { LOCK_FILE.matchEntire(it) }.mapTo(HashSet()) { m -> m.groupValues[1].ifEmpty { LockList.FIRST } }

    /** The lock that counts was just opened. */
    @Synchronized
    fun opened() {
        runCatching { list.settle() }
    }

    var current by mutableStateOf(vault(list.current))
        private set

    /** Oldest first. */
    var aside by mutableStateOf(list.aside.map { Aside(it.id, it.at, vault(it.id)) })
        private set

    private fun file(id: String) = if (id == LockList.FIRST) "app_lock_vault" else "app_lock_vault_$id"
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

    /** The lock goes off. Older ones that were set aside stay, and never take its place, also when the list is lost. */
    @Synchronized
    fun turnOff() {
        current.disable()
        if (aside.isNotEmpty()) runCatching { markOff(list.current) }
    }

    /** Written down with the lock itself, so that "off" can be told from "never finished". */
    private fun markOff(id: String) {
        if (!TwicePrefs.of(context, file(id)).edit().putBoolean(K_OFF, true).commit()) throw IOException("not saved")
    }

    /** "Try again" on the lock page: looks once more for a list that couldn't be read. */
    @Synchronized
    fun reload() {
        val before = list.current
        if (current.isOpen || !list.reload()) return
        aside = list.aside.map { a -> aside.find { it.id == a.id } ?: Aside(a.id, a.at, vault(a.id)) }
        if (list.current != before) current = vault(list.current)
    }

    private fun change(prepare: (LockVault) -> Unit) {
        list.settle()
        dropUnfinished()
        val now = System.currentTimeMillis()
        val taken = list.aside.map { it.id } + list.current
        val id = generateSequence(now) { it + 1 }.map(Long::toString).first { it !in taken }
        list.making(id)
        val next = vault(id)
        try {
            prepare(next)
            if (!next.enabled) markOff(id)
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
        if (id != LockList.FIRST) TwicePrefs.delete(context, file(id))
    }

    private companion object {
        const val K_OFF = "turned_off"
        val LOCK_FILE = Regex("app_lock_vault(?:_(\\d+))?(?:\\.xml|\\.copy(?:\\.unreadable-.*)?)")
    }
}
