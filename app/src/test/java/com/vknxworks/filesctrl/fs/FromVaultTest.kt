package com.vknxworks.filesctrl.fs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FromVaultTest {
    private val phone = Location("local", "/a.zip")

    @Test fun aVaultAndWhatIsInItAreSecret() {
        val vault = CryptoVfs.idFor(phone)
        assertTrue(CryptoVfs.fromVault(vault))
        assertTrue(CryptoVfs.fromVault(ArchiveVfs.idFor(Location(vault, "/b.zip"))))
        assertTrue(CryptoVfs.fromVault(ArchiveVfs.idFor(Location(ArchiveVfs.idFor(Location(vault, "/b.zip")), "/c.zip"))))
        assertTrue(CryptoVfs.fromVault("arc:not an id"))
    }

    @Test fun otherPlacesAreNot() {
        assertFalse(CryptoVfs.fromVault("local"))
        assertFalse(CryptoVfs.fromVault("net:1"))
        assertFalse(CryptoVfs.fromVault(ArchiveVfs.idFor(phone)))
    }
}
