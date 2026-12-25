package com.vknxworks.filesctrl.data.lock

import com.vknxworks.filesctrl.data.crypto.Texts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Which lock counts, whatever moment the phone stops at. */
class LockListTest {
    /** Remembers what is on the disk after every write, and can refuse one. */
    private class Disk(var all: Map<String, String> = emptyMap()) : Texts {
        val states = mutableListOf(all)
        var refuse = false
        override var damaged = false
        var back: Map<String, String>? = null
        override fun reload(): Boolean { all = back ?: return false; damaged = false; return true }
        override fun startNew(): Boolean { damaged = false; all = emptyMap(); return true }
        override fun get(name: String) = all[name]
        override fun names() = all.keys
        override fun put(changes: Map<String, String?>): Boolean {
            // As SharedPreferences: in memory it is changed also when the disk refuses.
            all = (all + changes).filterValues { it != null }.mapValues { it.value!! }
            if (refuse) { refuse = false; return false }
            states += all
            return true
        }
    }

    @Test fun stoppedAnywhereTheOldLockCountsOrBothAreThere() {
        val disk = Disk()
        val list = LockList(disk)
        list.making("1")
        list.switchTo("1", 100)
        assertEquals(3, disk.states.size)
        for (state in disk.states) {
            val after = LockList(Disk(state))
            if (after.current == LockList.FIRST) assertTrue(after.aside.isEmpty())
            else assertEquals("1" to listOf(LockList.Aside(LockList.FIRST, 100)), after.current to after.aside)
        }
        // Stopped before the switch: only what was being made can be cleared up.
        assertEquals("1", LockList(Disk(disk.states[1])).unfinished)
        assertNull(list.unfinished)
    }

    /** The list can't be read: the newest lock with a PIN counts, whatever else lies there. */
    @Test fun withoutTheListTheLocksThemselvesSayWhichCounts() {
        fun find(vararg pins: String, all: Set<String> = pins.toSet()) = LockList.find(all) { it in pins }
        assertEquals("first", find("first").current)
        assertEquals("200", find("first", "100", "200").current)
        assertEquals(listOf(LockList.Aside("first", 100), LockList.Aside("100", 200)), find("first", "100", "200").aside)
        // A reset that stopped before its PIN was there, and "lock off" with an older one kept: never open.
        assertEquals("first", find("first", all = setOf("first", "300")).current)
        assertEquals(LockList.Found("first", emptyList()), LockList.find(setOf("first")) { false })
        // Turned off while an older one was kept: stays off. A lock made after that counts again.
        fun off(vararg off: String) = LockList.find(setOf("first", "100", "200"), { it in off }) { it !in off }
        assertEquals(LockList.Found("200", listOf(LockList.Aside("first", 100), LockList.Aside("100", 200))), off("200"))
        assertEquals(LockList.Found("200", listOf(LockList.Aside("first", 200))), off("100"))
    }

    @Test fun theListIsOnlyWrittenAgainOnceTheLockWasOpened() {
        val disk = Disk(mapOf("current" to "9")).apply { damaged = true }
        val list = LockList(disk) { LockList.Found("200", listOf(LockList.Aside("first", 200))) }
        assertEquals("200", list.current)
        assertEquals(listOf(LockList.Aside("first", 200)), list.aside)
        assertEquals(1, disk.states.size)
        list.settle()
        val after = LockList(Disk(disk.all))
        assertEquals("200" to listOf(LockList.Aside("first", 200)), after.current to after.aside)
        assertEquals("200", list.current)
    }

    @Test fun aListThatCanBeReadAgainCounts() {
        val disk = Disk().apply { damaged = true }
        val list = LockList(disk) { LockList.Found("200", emptyList()) }
        assertEquals(false, list.reload())
        assertEquals("200", list.current)
        disk.back = mapOf("current" to "300", "aside" to "first@300")
        assertTrue(list.reload())
        assertEquals("300" to listOf(LockList.Aside("first", 300)), list.current to list.aside)
    }

    @Test fun aSecondResetKeepsTheFirstOne() {
        val list = LockList(Disk())
        for ((id, at) in listOf("1" to 100L, "2" to 200L)) { list.making(id); list.switchTo(id, at) }
        assertEquals("2", list.current)
        assertEquals(listOf(LockList.Aside("first", 100), LockList.Aside("1", 200)), list.aside)
        list.forget("1")
        assertEquals(listOf(LockList.Aside("first", 100)), list.aside)
    }

    @Test fun aLockThatCountsOrIsKeptIsNeverUnfinished() {
        val disk = Disk()
        val list = LockList(disk)
        list.making("1"); list.switchTo("1", 100)
        for (id in listOf("1", "first")) { disk.put(mapOf("making" to id)); assertNull(list.unfinished) }
    }

    @Test fun aRefusedWriteChangesNothing() {
        val disk = Disk()
        val list = LockList(disk)
        list.making("1")
        disk.refuse = true
        assertTrue(runCatching { list.switchTo("1", 100) }.exceptionOrNull() is IOException)
        assertEquals("first", list.current)
        assertTrue(list.aside.isEmpty())
        assertEquals("1", list.unfinished)
    }
}
