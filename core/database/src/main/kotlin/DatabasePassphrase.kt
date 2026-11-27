package com.usesecuro.core.database

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The SQLCipher key for `securo.db` (spec section 6, Persistence): 32 random bytes,
 * stored encrypted with a non-exportable Android Keystore AES-GCM key (StrongBox when present),
 * in `noBackupFilesDir` so it never leaves the device.
 */
@Singleton
class DatabasePassphrase @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val file: File get() = File(context.noBackupFilesDir, "database/passphrase.bin")

    /** Present once [database] is keyed with the raw key rather than the passphrase (see [keyFor]). */
    private val rawKeyMarker: File get() = File(context.noBackupFilesDir, "database/raw-key")

    /**
     * The key to open [database] with: the stored secret in SQLCipher's raw-key form, `x'<hex>'`.
     * Given as a passphrase, SQLCipher stretches it with PBKDF2 (256,000 iterations, about 350 ms)
     * for every connection it opens; the secret is already 32 random bytes, so that adds nothing.
     * A database created with the passphrase is re-keyed once. Call off the main thread.
     */
    @Synchronized
    fun keyFor(database: File): ByteArray {
        val secret = get()
        val rawKey = rawKeyOf(secret)
        if (!rawKeyMarker.exists()) {
            if (database.exists()) upgradeToRawKey(database, passphrase = secret, rawKey = rawKey)
            rawKeyMarker.parentFile?.mkdirs()
            rawKeyMarker.createNewFile()
        }
        return rawKey
    }

    /** Returns the secret, creating it on first use. */
    private fun get(): ByteArray {
        if (file.exists()) return decrypt(file.readBytes())
        val passphrase = ByteArray(PASSPHRASE_BYTES).also(SecureRandom()::nextBytes)
        file.parentFile?.mkdirs()
        file.writeBytes(encrypt(passphrase))
        return passphrase
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(plain)
        return ByteBuffer.allocate(1 + cipher.iv.size + encrypted.size)
            .put(cipher.iv.size.toByte())
            .put(cipher.iv)
            .put(encrypted)
            .array()
    }

    private fun decrypt(stored: ByteArray): ByteArray {
        val buffer = ByteBuffer.wrap(stored)
        val iv = ByteArray(buffer.get().toInt()).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        val cipher = Cipher.getInstance(TRANSFORMATION)
            .apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(GCM_TAG_BITS, iv)) }
        return cipher.doFinal(encrypted)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return try {
            generateKey(strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            generateKey(strongBox = false)
        }
    }

    private fun generateKey(strongBox: Boolean): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
            // No user authentication on purpose: the app opens without a lock (CLAUDE.md, Security).
            init(
                KeyGenParameterSpec.Builder( // NOSONAR
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(AES_KEY_BITS)
                    .setIsStrongBoxBacked(strongBox)
                    .build(),
            )
        }.generateKey()

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "securo.database.passphrase"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PASSPHRASE_BYTES = 32
    }
}

private const val AES_KEY_BITS = 256
