package com.vknxworks.filesctrl.data.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.security.InvalidKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Saved passwords when the phone can't use their key any more: kept as they are, and a new one can still be saved. */
class KeystoreTextTest {
    private class Phone : NamedKeys {
        val made = LinkedHashMap<String, SecretKey>()
        val dead = HashSet<String>()
        var busy = false
        override fun names() = made.keys.toList()
        override fun find(name: String): SecretKey? {
            if (busy) throw IOException("busy")
            if (name in dead) throw InvalidKeyException("dead")
            return made[name]
        }
        override fun make(name: String): SecretKey {
            check(name !in made) { "never over another key" }
            return KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { made[name] = it }
        }
        override fun isBusy(error: Throwable) = error is IOException
    }

    private val phone = Phone()
    private fun text() = KeystoreText("pw", phone)

    @Test fun savedAndOpenedWithOneKey() {
        val a = text().encrypt("one")
        val b = text().encrypt("two")
        assertTrue(a.startsWith("v1:") && b.startsWith("v1:"))
        assertEquals(listOf("one", "two"), listOf(a, b).map { text().decrypt(it) })
        assertEquals(setOf("pw"), phone.made.keys)
        assertEquals("", text().encrypt(""))
    }

    @Test fun withALostKeyANewPasswordIsSavedAndTheOldComesBackWithItsKey() {
        val old = text().encrypt("old")
        phone.dead += "pw"
        val t = text()
        assertNull(t.decrypt(old))
        val new = t.encrypt("new")
        assertTrue(new.startsWith("v2:") && KeystoreText.isEncrypted(new))
        assertEquals("new", text().decrypt(new))
        // The next start uses the same new key again.
        text().encrypt("more")
        assertEquals(2, phone.made.size)
        phone.dead.clear()
        assertEquals(listOf("old", "new"), listOf(old, new).map { text().decrypt(it) })
        assertEquals("more", text().decrypt(text().encrypt("more")))
    }

    @Test fun aBusyPhoneMakesNoOtherKey() {
        text().encrypt("old")
        phone.busy = true
        assertTrue(runCatching { text().encrypt("new") }.exceptionOrNull() is IOException)
        assertEquals(setOf("pw"), phone.made.keys)
        phone.busy = false
        assertTrue(text().encrypt("new").startsWith("v1:"))
    }

    @Test fun ordinaryTextIsNotTakenForEncrypted() {
        assertFalse(KeystoreText.isEncrypted("secret"))
        assertEquals("secret", text().decrypt("secret"))
    }
}
