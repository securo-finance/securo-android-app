package com.usesecuro.core.security.vault

import android.security.keystore.KeyPermanentlyInvalidatedException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A new biometric was enrolled (or the lock screen removed): the vault can never be opened again. */
class VaultKeyInvalidatedException(cause: Throwable? = null) :
    GeneralSecurityException("Vault key permanently invalidated", cause)

/**
 * Stores the session token encrypted with a Keystore key (spec section 8, STORAGE-1 and M1: tokens
 * only in the Keystore-backed vault).
 *
 * - **Unlocked** mode: the key needs no user authentication; the token is readable at startup.
 * - **Locked** mode (app lock on): the key requires authentication for every use, so sealing and
 *   unsealing need a [Cipher] that BiometricPrompt has authenticated.
 *
 * File layout: magic, version, mode, IV length, IV, ciphertext (GCM, with [ASSOCIATED_DATA]).
 */
class TokenVault(
    private val keyProvider: VaultKeyProvider,
    /** Resolved on first use, inside [ioDispatcher]: finding an app folder can touch the disk. */
    fileProvider: () -> File,
    private val ioDispatcher: CoroutineDispatcher,
) {
    constructor(keyProvider: VaultKeyProvider, file: File, ioDispatcher: CoroutineDispatcher) : this(keyProvider, { file }, ioDispatcher)

    private val file: File by lazy(fileProvider)

    enum class Mode { EMPTY, UNLOCKED, LOCKED }

    suspend fun mode(): Mode = withContext(ioDispatcher) { readBlob()?.mode ?: Mode.EMPTY }

    suspend fun sealUnlocked(token: String) = withContext(ioDispatcher) {
        val cipher = newCipher().apply { initEncrypt(keyProvider.key(userAuthenticationRequired = false)) }
        writeBlob(Blob(Mode.UNLOCKED, cipher.iv, cipher.doFinal(token.encodeToByteArray())))
    }

    suspend fun unsealUnlocked(): String = withContext(ioDispatcher) {
        val blob = readBlob()?.takeIf { it.mode == Mode.UNLOCKED } ?: throw IOException("No unlocked token")
        val cipher = newCipher().apply { initDecrypt(keyProvider.key(userAuthenticationRequired = false), blob.iv) }
        cipher.doFinal(blob.ciphertext).decodeToString()
    }

    /**
     * Cipher to authenticate with BiometricPrompt, then pass to [sealLocked]. It is only
     * initialized: with a key that requires authentication for every use, any other operation
     * (even adding the associated data) before the prompt fails with KEY_USER_NOT_AUTHENTICATED
     * and leaves the cipher unusable.
     */
    fun lockedSealCipher(): Cipher =
        newCipher().apply { initEncrypt(keyProvider.key(userAuthenticationRequired = true), withAssociatedData = false) }

    suspend fun sealLocked(token: String, authenticatedCipher: Cipher) = withContext(ioDispatcher) {
        authenticatedCipher.updateAAD(ASSOCIATED_DATA)
        val ciphertext = authenticatedCipher.doFinal(token.encodeToByteArray())
        writeBlob(Blob(Mode.LOCKED, authenticatedCipher.iv, ciphertext))
    }

    /** Cipher to authenticate with BiometricPrompt, then pass to [unsealLocked] (only initialized, see [lockedSealCipher]). */
    suspend fun lockedUnsealCipher(): Cipher = withContext(ioDispatcher) {
        val blob = readBlob()?.takeIf { it.mode == Mode.LOCKED } ?: throw IOException("No locked token")
        newCipher().apply { initDecrypt(keyProvider.key(userAuthenticationRequired = true), blob.iv, withAssociatedData = false) }
    }

    suspend fun unsealLocked(authenticatedCipher: Cipher): String = withContext(ioDispatcher) {
        val blob = readBlob()?.takeIf { it.mode == Mode.LOCKED } ?: throw IOException("No locked token")
        authenticatedCipher.updateAAD(ASSOCIATED_DATA)
        authenticatedCipher.doFinal(blob.ciphertext).decodeToString()
    }

    /** Deletes the stored value and, with [deleteKeys], both keys; the next session starts with fresh keys. */
    suspend fun clear(deleteKeys: Boolean = true) = withContext(ioDispatcher) {
        file.delete()
        if (deleteKeys) keyProvider.deleteKeys()
    }

    private fun newCipher(): Cipher = Cipher.getInstance(TRANSFORMATION)

    private fun Cipher.initEncrypt(key: SecretKey, withAssociatedData: Boolean = true) = invalidationAware {
        // The Keystore picks a fresh random IV for every encryption.
        init(Cipher.ENCRYPT_MODE, key)
        if (withAssociatedData) updateAAD(ASSOCIATED_DATA)
    }

    private fun Cipher.initDecrypt(key: SecretKey, iv: ByteArray, withAssociatedData: Boolean = true) = invalidationAware {
        init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (withAssociatedData) updateAAD(ASSOCIATED_DATA)
    }

    private inline fun invalidationAware(block: () -> Unit) {
        try {
            block()
        } catch (exception: KeyPermanentlyInvalidatedException) {
            throw VaultKeyInvalidatedException(exception)
        }
    }

    private fun readBlob(): Blob? {
        if (!file.exists()) return null
        return DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != MAGIC || input.readByte().toInt() != VERSION) throw IOException("Unknown vault format")
            val mode = Mode.entries.getOrNull(input.readByte().toInt()) ?: throw IOException("Unknown vault mode")
            val iv = ByteArray(input.readUnsignedByte()).also(input::readFully)
            Blob(mode, iv, input.readBytes())
        }
    }

    private fun writeBlob(blob: Blob) {
        val bytes = ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeInt(MAGIC)
                output.writeByte(VERSION)
                output.writeByte(blob.mode.ordinal)
                output.writeByte(blob.iv.size)
                output.write(blob.iv)
                output.write(blob.ciphertext)
            }
        }.toByteArray()
        // Write-then-rename, so a crash never leaves a half-written vault.
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeBytes(bytes)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private class Blob(val mode: Mode, val iv: ByteArray, val ciphertext: ByteArray)

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val MAGIC = 0x53565431 // "SVT1"
        const val VERSION = 1
        val ASSOCIATED_DATA = "securo-token-vault-v1".encodeToByteArray()
    }
}
