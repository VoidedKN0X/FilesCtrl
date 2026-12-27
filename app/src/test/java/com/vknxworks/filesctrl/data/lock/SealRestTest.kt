package com.vknxworks.filesctrl.data.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The mark for "not everything is sealed" goes only when everything is, on the disk too. */
class SealRestTest {
    private var open = true
    private var diskWorks = true
    private var silent = emptySet<String>()
    private var memory = mapOf("a" to "one", "b" to "two")
    private var disk = memory
    private var writes = 0
    private var readable = true
    private var mark = true

    private val rest = SealRest({ memory.values.takeIf { readable } }, { it.takeIf { v -> v !in silent } }) {
        writes++
        if (open) memory = memory.mapValues { (_, v) -> if (LockVault.isSealed(v) || v in silent) v else "vault1:$v" }
        if (diskWorks) disk = memory
        diskWorks
    }

    /** What an unlock does. */
    private fun unlock() { if (rest.run() && open) mark = false }
    private fun allSealedOnDisk() = disk.values.all(LockVault::isSealed)

    @Test fun closedMeanwhileKeepsTheMarkAndTheNextUnlockFinishesIt() {
        open = false
        assertFalse(rest.run()); assertFalse(allSealedOnDisk())
        open = true
        unlock()
        assertTrue(allSealedOnDisk()); assertFalse(mark)
    }

    @Test fun notSavedKeepsTheMarkAlsoWhenMemorySaysOtherwise() {
        diskWorks = false
        assertFalse(rest.run()); assertFalse(allSealedOnDisk())
        unlock()
        assertTrue(mark); assertFalse(allSealedOnDisk())
        diskWorks = true
        unlock()
        assertFalse(mark); assertTrue(allSealedOnDisk())
    }

    @Test fun oneThatDoesNotAnswerKeepsTheMarkAndTheOthersAreSealed() {
        silent = setOf("two")
        unlock()
        assertTrue(mark); assertEquals(mapOf("a" to "vault1:one", "b" to "two"), disk); assertEquals(1, writes)
        // Still silent: tried again, and nothing written for it.
        unlock()
        assertTrue(mark); assertEquals(1, writes)
        silent = emptySet()
        unlock()
        assertFalse(mark); assertTrue(allSealedOnDisk())
    }

    @Test fun nothingIsWrittenWhenAllIsSealed() {
        memory = mapOf("a" to "vault1:one", "empty" to ""); disk = memory
        unlock()
        assertFalse(mark); assertEquals(0, writes)
    }

    @Test fun aFileThatCannotBeReadIsNotSealed() {
        readable = false
        unlock()
        assertTrue(mark); assertEquals(0, writes)
    }

    @Test fun aWriteThatThrowsIsNotSealed() {
        val r = SealRest({ listOf("one") }, { it }) { throw java.io.IOException("full") }
        assertFalse(r.run())
    }
}
