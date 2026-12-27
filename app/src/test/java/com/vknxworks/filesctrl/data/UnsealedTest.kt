package com.vknxworks.filesctrl.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Turning the app lock off with saved vault passwords: nothing that couldn't be opened may stay behind with a lock that goes. */
class UnsealedTest {
    private val asIs: (String) -> String? = { it }
    private val opens: (String) -> String? = { if (it == "vault1:mine") "one" else null }

    @Test fun allOpenAtOnce() =
        assertEquals(mapOf("a" to "one", "b" to "two"), unsealed(mapOf("a" to "vault1:mine", "b" to "two"), aside = false, asIs, opens))

    @Test fun oneThatDoesNotOpenStopsIt() =
        assertNull(unsealed(mapOf("a" to "vault1:mine", "b" to "vault1:other"), aside = false, asIs, opens))

    @Test fun oneOfAnOlderLockThatIsKeptStaysAsItIs() =
        assertEquals(mapOf("a" to "one"), unsealed(mapOf("a" to "vault1:mine", "b" to "vault1:other"), aside = true, asIs, opens))

    @Test fun theStorageNotAnsweringStopsItAlsoWithAnOlderLock() {
        for (aside in listOf(true, false)) assertNull(unsealed(mapOf("a" to "vault1:mine"), aside, { null }, opens))
    }

    @Test fun eachIsReadOnce() {
        var reads = 0
        unsealed(mapOf("a" to "vault1:mine", "b" to "two"), aside = false, { reads++; it }, opens)
        assertEquals(2, reads)
    }
}
