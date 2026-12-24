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
