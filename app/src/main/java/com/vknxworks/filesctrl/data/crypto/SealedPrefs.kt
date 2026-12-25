package com.vknxworks.filesctrl.data.crypto

import android.content.SharedPreferences
import com.vknxworks.filesctrl.data.lock.TwicePrefs
import java.io.IOException

/**
 * Seals and opens the text values FilesCtrl keeps in SharedPreferences (the saved servers, the bookmarks, the
 * open tabs and the last "Save to" folder) with the app's data key. Nothing is ever stored unencrypted.
 *
 * [prepare] asks the phone's secure hardware for the key and is slow: it runs on the background threads that
 * load the saved servers and bookmarks when the app starts. [seal] and [open] are meant for after that, when
 * the key is in memory (or known to be missing) and they cost next to nothing.
 */
class SealedPrefs(private val keys: DataKeyStore) {
    /**
     * Gets the data key ready, making it at the first start. [needed]: something is saved that only this key opens. When
     * nothing is, a key that is lost makes way for a new one (it is kept aside). Slow; never on the main thread.
     */
    fun prepare(needed: () -> Boolean = { true }) {
        if (keys.get(create = true) == null && keys.state == DataKeyStore.State.LOST && !needed()) keys.startNew()
    }

    /** [plain] as it should be stored, or null when it can't be sealed: then nothing may be written. */
    fun seal(plain: String): String? = keys.get(create = true)?.let { SealedText.seal(it, plain) }

    /**
     * The text behind a stored value: ordinary text (from before encryption) as it is, sealed text opened. Null when it
     * can't be opened. [older]: also with the data keys that were kept aside.
     */
    fun open(stored: String, older: Boolean = false): String? {
        if (!SealedText.isSealed(stored)) return stored
        for (key in listOfNotNull(keys.get(create = false)) + if (older) keys.older() else emptyList()) {
            runCatching { SealedText.open(key, stored) }.onSuccess { return it }
        }
        return null
    }

    /** The key can't be had right now, and may come back by itself. */
    val busy: Boolean get() = keys.state == DataKeyStore.State.BUSY

    /** Asks the secure hardware for the key again, after it couldn't be had. Slow; never on the main thread. */
    fun retry() {
        keys.reset()
        keys.get(create = false)
    }

    /**
     * Your choice, after what can't be opened: a key to save new things with. One that still works stays, one that doesn't
     * is kept aside. False when there is none to be had. Slow; off the main thread.
     */
    fun startNew(): Boolean = keys.startNew() != null
}

/** The texts one SharedPreferences file holds; every change is one step, and on the disk when it returns true. */
interface Texts {
    fun get(name: String): String?
    fun names(): Set<String>

    /** Null removes. */
    fun put(changes: Map<String, String?>): Boolean

    /** Something was saved and none of it can be read: that isn't "nothing saved". Nothing is written while it is so. */
    val damaged: Boolean get() = false

    /** Looks again after [damaged]. True when there is something now. */
    fun reload(): Boolean = false

    /** Your choice after [damaged]: what can't be read is put aside. False: nothing changed. */
    fun startNew(): Boolean = true
}

class PrefTexts(private val sp: SharedPreferences) : Texts {
    override val damaged: Boolean get() = (sp as? TwicePrefs)?.unreadable == true
    override fun reload(): Boolean = (sp as? TwicePrefs)?.reload() == true
    override fun startNew(): Boolean = (sp as? TwicePrefs)?.startNew() != false
    override fun get(name: String): String? = sp.getString(name, null)
    override fun names(): Set<String> = sp.all.keys
    override fun put(changes: Map<String, String?>): Boolean =
        sp.edit().apply { changes.forEach { (k, v) -> if (v == null) remove(k) else putString(k, v) } }.commit()
}

/**
 * One saved list (the servers, the bookmarks), sealed under [name] in [texts]. What can't be opened is never deleted or
 * written over: it stays, or is kept aside as `<name>_unreadable_<time>` once you chose to start empty, and is tried
 * again at every start.
 */
class SealedEntry(private val texts: Texts, private val sealer: SealedPrefs, private val name: String = "list") {
    /**
     * There is a saved list and it can't be opened. The keys that were kept aside count too: "Start without them" that was
     * cut off can leave the list in its place while its key is already aside.
     */
    fun shut(): Boolean = damaged || texts.get(name)?.let { sealer.open(it, older = true) == null } == true

    /** The file it is kept in is damaged, and so is its copy: no key opens that. */
    val damaged: Boolean get() = texts.damaged

    /** Looks again after [damaged]. */
    fun reload() = texts.reload()

    /** The list's text, null when there is none (or [shut]). */
    fun read(): String? = texts.get(name)?.let { sealer.open(it, older = true) }

    fun isSealed(): Boolean = texts.get(name)?.let(SealedText::isSealed) != false

    /** Something here, or kept aside, is sealed. */
    fun needsKey(): Boolean = texts.get(name)?.let(SealedText::isSealed) == true

    /** Replaces the list in one step. Throws, and changes nothing, when it can't be sealed or saved. */
    fun write(plain: String) {
        if (shut()) throw IOException("a list that can't be opened is there")
        val sealed = sealer.seal(plain) ?: throw IOException("the phone's secure storage gives no key")
        if (!texts.put(mapOf(name to sealed))) throw IOException("not saved")
    }

    /** Something was kept aside and is still there. */
    fun hasAside(): Boolean = texts.names().any { it.startsWith("${name}_unreadable") }

    /** What was kept aside and opens (again): under which name, and its text. */
    fun older(): Map<String, String> = texts.names().filter { it.startsWith("${name}_unreadable") }.sorted()
        .mapNotNull { n -> texts.get(n)?.let { sealer.open(it, older = true) }?.let { n to it } }.toMap()

    /** The list is [plain] now, with everything of [older] in it: those copies go in the same step. */
    fun writeWith(plain: String, older: Set<String>): Boolean {
        val sealed = sealer.seal(plain) ?: return false
        return texts.put(mapOf<String, String?>(name to sealed) + older.associateWith { null })
    }

    /** Keeps a list that can't be opened under a name of its own. */
    fun setAside(): Boolean {
        if (damaged) return texts.startNew()
        val stored = texts.get(name) ?: return true
        var time = System.currentTimeMillis()
        while ("${name}_unreadable_$time" in texts.names()) time++
        return texts.put(mapOf("${name}_unreadable_$time" to stored, name to null))
    }
}
