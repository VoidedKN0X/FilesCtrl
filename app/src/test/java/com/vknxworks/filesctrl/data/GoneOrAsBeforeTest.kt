package com.vknxworks.filesctrl.data

import android.content.SharedPreferences
import com.vknxworks.filesctrl.data.crypto.DataKeyStore
import com.vknxworks.filesctrl.data.crypto.KeyWrapper
import com.vknxworks.filesctrl.data.crypto.PrefTexts
import com.vknxworks.filesctrl.data.crypto.SealedEntry
import com.vknxworks.filesctrl.data.crypto.SealedPrefs
import com.vknxworks.filesctrl.data.lock.TwicePrefs
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is removed only counts when it is gone from the disk; here nothing can be written. */
class GoneOrAsBeforeTest {
    /** As Android's: a save that can't put the old file away says false, and only the memory has the change. */
    private class FakePrefs(private val file: File) : SharedPreferences {
        private var now: Map<String, Any> = if (file.exists()) read() else emptyMap()
        private fun read() = Regex("<(string|long) name=\"([^\"]*)\"(?: value=\"(\\d+)\" /|>([^<]*)</string)>").findAll(file.readText())
            .associate { val g = it.groupValues; g[2] to if (g[1] == "long") g[3].toLong() else g[4] }
        override fun getAll(): Map<String, *> = now
        override fun edit() = object : SharedPreferences.Editor {
            private val next = now.toMutableMap()
            private fun put(k: String, v: Any?) = apply { if (v == null) next.remove(k) else next[k] = v }
            override fun putString(k: String, v: String?) = put(k, v)
            override fun putInt(k: String, v: Int) = error("not used")
            override fun putLong(k: String, v: Long) = put(k, v)
            override fun putBoolean(k: String, v: Boolean) = error("not used")
            override fun putFloat(k: String, v: Float) = error("not used")
            override fun putStringSet(k: String, v: Set<String>?) = error("not used")
            override fun remove(k: String) = put(k, null)
            override fun clear() = apply { next.clear() }
            override fun apply() { commit() }
            override fun commit(): Boolean {
                now = next.toMap()
                val bak = File(file.path + ".bak")
                if (file.exists() && !file.renameTo(bak)) return false
                return runCatching {
                    file.writeText(now.entries.joinToString("\n", "<map>\n", "\n</map>\n") { (k, v) -> if (v is Long) "<long name=\"$k\" value=\"$v\" />" else "<string name=\"$k\">$v</string>" })
                    bak.delete()
                }.isSuccess
            }
        }
        override fun contains(k: String) = k in now
        override fun getString(k: String, d: String?) = now[k] as? String ?: d
        override fun getInt(k: String, d: Int) = d
        override fun getLong(k: String, d: Long) = now[k] as? Long ?: d
        override fun getBoolean(k: String, d: Boolean) = d
        override fun getFloat(k: String, d: Float) = d
        override fun getStringSet(k: String, d: Set<String>?): Set<String>? = d
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private val dir = Files.createTempDirectory("gone").toFile()
    private val prefsDir = File(dir, "shared_prefs").apply { mkdirs() }
    private val copyDir = File(dir, "no_backup").apply { mkdirs() }

    /** As at a start of the app: read from the disk. */
    private fun start(): TwicePrefs = File(prefsDir, "x.xml").let { TwicePrefs(FakePrefs(it), it, File(copyDir, "x.copy"), null, Runnable::run) }

    /** Nothing can be written any more. Says so itself: for root it could, and the test would prove nothing. */
    private fun shut() = listOf(prefsDir, copyDir).forEach {
        it.setWritable(false)
        assertTrue("this folder can still be written to", runCatching { File(it, "try").writeText("x") }.isFailure)
    }
    private fun open() = listOf(prefsDir, copyDir).forEach { it.setWritable(true) }

    @After fun clean() { open(); dir.deleteRecursively() }

    @Test fun aVaultPasswordThatCouldntBeDeletedIsStillThere() {
        start().edit().putString("one", "a").putString("two", "b").commit()
        val sp = start()
        shut()
        repeat(2) { assertFalse(sp.goneOrAsBefore("one") { sp.edit().remove("one").commit() }) }
        assertEquals("a", sp.getString("one", null))
        assertEquals("a", start().getString("one", null))
        open()
        // Another change is saved, and takes nothing away.
        assertTrue(sp.edit().putString("three", "c").commit())
        assertEquals(setOf("one", "two", "three"), start().all.keys)
        assertTrue(sp.goneOrAsBefore("one") { sp.edit().remove("one").commit() })
        assertEquals(setOf("two", "three"), start().all.keys)
    }

    @Test fun forgettingAllOfThemThatFailsKeepsAllOfThem() {
        start().edit().putString("one", "a").putString("two", "b").commit()
        val sp = start()
        shut()
        repeat(2) { assertFalse(sp.goneOrAsBefore("") { sp.forget() }) }
        assertEquals(setOf("one", "two"), sp.all.keys)
        assertEquals(setOf("one", "two"), start().all.keys)
        open()
        assertTrue(sp.goneOrAsBefore("") { sp.forget() })
        assertTrue(start().all.isEmpty())
    }

    /** What "remove server" relies on: the shorter list isn't saved, that is an error, and the whole one is there at the next start. */
    @Test fun aShorterServerListThatCouldntBeSavedIsAnError() {
        val keys = object : KeyWrapper {
            override fun wrap(plain: ByteArray) = plain
            override fun unwrap(wrapped: ByteArray) = wrapped
        }
        fun entry() = SealedPrefs(DataKeyStore(dir, keys)).let { s -> SealedEntry(PrefTexts(start()), s).also { e -> s.prepare { e.needsKey() } } }
        entry().write("[1,2]")
        val e = entry()
        shut()
        repeat(2) { assertTrue(runCatching { e.write("[1]") }.isFailure) }
        assertEquals("[1,2]", entry().read())
        open()
        e.write("[1]")
        assertEquals("[1]", entry().read())
    }
}
