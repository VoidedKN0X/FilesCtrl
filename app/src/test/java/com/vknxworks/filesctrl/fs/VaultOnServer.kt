package com.vknxworks.filesctrl.fs

import com.vknxworks.filesctrl.crypt.VaultDataException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** A vault with one file whose encrypted contents are [at] on the server [remote]; the rest is on this computer. */
internal class VaultOnServer(private val remote: Vfs, private val at: String) {
    private val tmp = Files.createTempDirectory("vault").toFile()
    private val ref = ReferenceVault(File(tmp, "Vault")).apply { create(); addFile("one", "", "secret".toByteArray()) }
    private val stored = File(ref.dirFor(""), ref.encName("one", ""))
    val whole: ByteArray = stored.readBytes()
    private val here = DirVfs(tmp)
    private val path = "/" + stored.relativeTo(tmp).path
    private val vault = CryptoVfs("crypt:s", {
        object : Vfs by here {
            override fun stat(path: String) = if (path == this@VaultOnServer.path) remote.stat(at) else here.stat(path)
            override fun fileSize(path: String) = if (path == this@VaultOnServer.path) remote.fileSize(at) else here.fileSize(path)
            override fun openRead(path: String) = if (path == this@VaultOnServer.path) remote.openRead(at) else here.openRead(path)
        }
    }, "/Vault").apply { unlock(ref.password.toCharArray()) }

    /** [good]: the file is whole. [sized]: the server says how big it is. */
    fun check(good: Boolean, sized: Boolean) {
        val size = vault.stat("/one").size
        assertEquals(if (good && sized) 6L else -1L, size)
        val text = try { vault.openRead("/one").use { String(it.readBytes()) } } catch (e: IOException) { assertTrue("$e", e is VaultDataException); null }
        assertEquals(if (good) "secret" else null, text)
        // Another app never gets an empty file instead.
        val reader = try { VaultFileReader(vault, "/one", size) } catch (_: IOException) { null }
        assertEquals(good && sized, reader != null)
        reader?.use { val b = ByteArray(10); assertEquals(6, it.read(0, b, 10)); assertEquals("secret", String(b, 0, 6)) }
    }
}
