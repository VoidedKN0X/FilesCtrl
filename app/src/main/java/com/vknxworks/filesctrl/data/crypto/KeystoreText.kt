package com.vknxworks.filesctrl.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.R
import com.vknxworks.filesctrl.data.lock.keystoreIsBusy
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The phone's keys, by name. */
interface NamedKeys {
    fun names(): List<String>
    fun find(name: String): SecretKey?
    fun make(name: String): SecretKey
    fun isBusy(error: Throwable): Boolean
}

/** Keys in the Android Keystore, which never leave the phone. */
object KeystoreKeys : NamedKeys {
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    override fun names(): List<String> = store().aliases().toList()
    override fun find(name: String) = store().getKey(name, null) as? SecretKey
    override fun make(name: String): SecretKey {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }
    override fun isBusy(error: Throwable) = keystoreIsBusy(error)
}

/**
 * Encrypts one saved password at a time with a key of the phone: "v1:" + Base64 with the key called [alias], or
 * "v2:<key>:" + Base64 with a later one. A later one is only made when the phone can't use the ones before it any more,
 * so a new password can always be saved. No key is ever deleted: what it encrypted may open again.
 */
class KeystoreText(private val alias: String, private val keys: NamedKeys = KeystoreKeys) {
    /** Looked up once instead of for every password. Forgotten again if using it fails. */
    private val cached = HashMap<String, SecretKey>()
    /** The key that encrypted last. */
    private var current: String? = null

    /** Empty stays empty. Throws when it can't be encrypted: it is never stored readable. */
    @Synchronized
    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        try {
            val there = current?.let(::listOf) ?: keys.names().let { all -> all.filter { it.startsWith(alias + "_k") } + all.filter { it == alias } }
            for (name in there) {
                try {
                    return encryptWith(name, plain)
                } catch (e: Exception) {
                    cached.remove(name)
                    current = null
                    // Busy: the same key may work in a moment, so no other is made for that.
                    if (keys.isBusy(e)) throw e
                }
            }
            val name = if (there.isEmpty()) alias else alias + "_k" + ByteArray(6).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
            cached[name] = keys.make(name)
            return encryptWith(name, plain)
        } catch (e: Exception) {
            cached.clear()
            throw IOException(App.str(R.string.couldn_t_encrypt_the_password_with, e.javaClass.simpleName), e)
        }
    }

    private fun encryptWith(name: String, plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, checkNotNull(key(name)) { "no key" })
        val data = Base64.getEncoder().encodeToString(c.iv + c.doFinal(plain.toByteArray()))
        current = name
        return if (name == alias) "v1:$data" else "v2:${name.removePrefix(alias + "_k")}:$data"
    }

    private fun key(name: String): SecretKey? = cached[name] ?: keys.find(name)?.also { cached[name] = it }

    /** Null when it can't be opened right now: whoever asks keeps [stored] as it is. Text without the mark is as it was. */
    @Synchronized
    fun decrypt(stored: String): String? {
        if (!isEncrypted(stored)) return stored
        val name = if (stored.startsWith("v1:")) alias else alias + "_k" + stored.removePrefix("v2:").substringBefore(':')
        return try {
            val raw = Base64.getDecoder().decode(stored.substringAfterLast(':'))
            // Reading never makes a key.
            val key = key(name) ?: return null
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, raw, 0, 12))
            String(c.doFinal(raw, 12, raw.size - 12))
        } catch (_: Exception) {
            cached.remove(name)
            null
        }
    }

    companion object {
        fun isEncrypted(stored: String) = stored.startsWith("v1:") || stored.startsWith("v2:")
    }
}
