package com.vknxworks.filesctrl.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What happens to a server's saved password and SSH key that can't be opened when you save something new. */
class KeptTest {
    private val server = NetServer(id = "a", type = Proto.SFTP, host = "192.168.0.10", username = "alice")

    /** As [ServerStore] writes one server. */
    private fun save(s: NetServer, k: KeptSecrets?) =
        KeptSecrets.stored(s.password, k?.password, { "vault($it)" }, { "phone($it)" }) to
            KeptSecrets.stored(s.privateKey, k?.privateKey, { "vault($it)" }, { "phone($it)" })

    @Test fun aNewPasswordTakesThePlaceOfOneThatIsSealed() {
        val kept = KeptSecrets(Kept.Sealed("old"), null)
        assertEquals("phone(vault(new))" to "", save(server.copy(password = "new"), kept))
    }

    @Test fun aNewPasswordLeavesTheKeyThatCantBeOpened() {
        for (key in listOf(Kept.Stuck("stored key"), Kept.Sealed("sealed key"))) {
            val kept = KeptSecrets(Kept.Stuck("stored pw"), key)
            val s = server.copy(password = "new")
            val expected = if (key is Kept.Stuck) "stored key" else "phone(sealed key)"
            assertEquals("phone(vault(new))" to expected, save(s, kept))
            // And the next time something else of the server is saved.
            assertEquals("phone(vault(new))" to expected, save(s, kept.after(s)))
        }
    }

    @Test fun nothingTypedWritesBothBackAsTheyWere() {
        assertEquals("p" to "phone(k)", save(server, KeptSecrets(Kept.Stuck("p"), Kept.Sealed("k"))))
        assertEquals("" to "", save(server, null))
    }

    @Test fun openingWithAnOldLockNeverReplacesWhatYouTypedSince() {
        val open: (String) -> String? = { if (it.startsWith("old:")) it.removePrefix("old:") else null }
        val kept = KeptSecrets(Kept.Sealed("old:pw"), Kept.Sealed("old:key"))
        assertEquals(server.copy(password = "pw", privateKey = "key") to KeptSecrets(null, null), kept.openInto(server, open))
        assertEquals("new", kept.openInto(server.copy(password = "new"), open)!!.first.password)
    }

    @Test fun whatAnotherLockSealedStaysForThatLock() {
        val open: (String) -> String? = { if (it == "mine") "pw" else null }
        val other = Kept.Sealed("other")
        assertNull(KeptSecrets(other, Kept.Stuck("x")).openInto(server, open))
        assertEquals(KeptSecrets(null, other), KeptSecrets(Kept.Sealed("mine"), other).openInto(server, open)!!.second)
        assertTrue(KeptSecrets(null, other).sealed)
    }
}
