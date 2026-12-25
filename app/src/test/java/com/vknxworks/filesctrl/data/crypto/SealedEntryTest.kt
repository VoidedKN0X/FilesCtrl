package com.vknxworks.filesctrl.data.crypto

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The saved servers and bookmarks when the phone's secure storage doesn't give the key. */
class SealedEntryTest {
    private class Hardware : KeyWrapper {
        var made = 0
        val dead = HashSet<Int>()
        var busy = false
        override fun wrap(plain: ByteArray): ByteArray = if (busy) error("busy") else byteArrayOf((++made).toByte()) + plain
        override fun unwrap(wrapped: ByteArray): ByteArray = if (busy || wrapped[0].toInt() in dead) error("no") else wrapped.drop(1).toByteArray()
        override fun isBusy(error: Throwable) = busy
        fun allDead() { dead += 1..made }
    }

    private class Memory : Texts {
        val all = HashMap<String, String>()
        override var damaged = false
        override fun startNew(): Boolean { damaged = false; return true }
        override fun get(name: String) = all[name]
        override fun names(): Set<String> = all.keys.toSet()
        override fun put(changes: Map<String, String?>): Boolean {
            changes.forEach { (k, v) -> if (v == null) all.remove(k) else all[k] = v }
            return true
        }
    }

    private lateinit var dir: File
    private val hw = Hardware()
    private val texts = Memory()

    @Before fun setUp() { dir = Files.createTempDirectory("files").toFile() }
    @After fun tearDown() { dir.deleteRecursively() }

    /** As at every start of the app. */
    private fun start(): Pair<SealedPrefs, SealedEntry> {
        val prefs = SealedPrefs(DataKeyStore(dir, hw))
        val entry = SealedEntry(texts, prefs)
        prefs.prepare { entry.needsKey() }
        return prefs to entry
    }

    /** The file and its copy can't be read: nothing looks saved, and still nothing is written until you choose. */
    @Test fun aDamagedFileIsNotAnEmptyList() {
        texts.damaged = true
        val (_, e) = start()
        assertTrue(e.shut())
        assertNull(e.read())
        assertTrue(runCatching { e.write("[]") }.isFailure)
        assertTrue(texts.all.isEmpty())
        assertTrue(e.setAside())
        e.write("[2]")
        assertEquals("[2]", start().second.read())
    }

    @Test fun aLostOrBusyKeyChangesNothing() {
        start().second.write("[1]")
        val before = texts.all.toMap()
        for (busy in listOf(true, false)) {
            hw.busy = busy
            if (!busy) hw.allDead()
            val (_, e) = start()
            assertTrue(e.shut())
            assertNull(e.read())
            assertTrue(runCatching { e.write("[]") }.isFailure)
            assertEquals(before, texts.all.toMap())
        }
        hw.dead.clear()
        assertEquals("[1]", start().second.read())
    }

    @Test fun startingEmptyTwiceKeepsBothAndBothComeBack() {
        for (n in 1..2) {
            start().second.write("[$n]")
            hw.allDead()
            val (p, e) = start()
            assertTrue(p.startNew())
            assertTrue(e.setAside())
            assertFalse(e.shut())
        }
        val (_, e) = start()
        e.write("[3]")
        assertEquals(emptyMap<String, String>(), e.older())
        assertEquals(3, texts.all.size)
        hw.dead.clear()
        val (_, back) = start()
        assertEquals(setOf("[1]", "[2]"), back.older().values.toSet())
        assertTrue(back.writeWith("[3,1,2]", back.older().keys))
        assertEquals(1, texts.all.size)
        assertEquals("[3,1,2]", start().second.read())
    }

    @Test fun whatAnEarlierVersionKeptAsideIsFoundToo() {
        start().second.write("[1]")
        texts.all["list_unreadable"] = texts.all.remove("list")!!
        assertEquals(mapOf("list_unreadable" to "[1]"), start().second.older())
    }

    @Test fun neverStoredReadable() {
        hw.busy = true
        val (p, e) = start()
        assertNull(p.seal("[1]"))
        assertTrue(runCatching { e.write("[1]") }.isFailure)
        assertTrue(texts.all.isEmpty())
        hw.busy = false
        val (_, later) = start()
        later.write("[1]")
        assertTrue(texts.all.values.all(SealedText::isSealed))
        // From before encryption: read as it is, then sealed.
        texts.all["list"] = "[2]"
        assertFalse(later.isSealed())
        later.write(later.read()!!)
        assertTrue(later.isSealed())
        assertEquals("[2]", later.read())
    }

    @Test fun aLostKeyThatNothingNeedsMakesWay() {
        start()
        hw.allDead()
        val (_, e) = start()
        e.write("[1]")
        assertEquals("[1]", start().second.read())
    }

    @Test fun startingEmptyCutOffAfterTheNewKeyStillComesBack() {
        start().second.write("[1]")
        hw.allDead()
        // The new key is there, and the app ends before the list was moved aside.
        assertTrue(start().first.startNew())
        assertTrue(start().second.shut())
        hw.dead.clear()
        val (_, e) = start()
        assertFalse(e.shut())
        assertEquals("[1]", e.read())
        e.write("[1,2]")
        assertEquals("[1,2]", start().second.read())
    }
}
