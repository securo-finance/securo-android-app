package com.usesecuro.core.security.vault

import kotlinx.coroutines.CoroutineDispatcher
import java.io.File
import java.io.IOException
import javax.crypto.Cipher

/** The sign-in details kept for "Use fingerprint". [toString] never prints the password. */
class StoredCredentials(val email: String, val password: CharArray) {
    /** Overwrites the password in memory once it has been used. */
    fun wipe() = password.fill('\u0000')

    override fun toString(): String = "StoredCredentials(email=$email, password=██)"
}

/**
 * The email and password behind "Use fingerprint": when the session token expires (Securo issues
 * one JWT with a fixed lifetime and no refresh token), they sign the user back in after
 * BiometricPrompt, instead of the user typing the password again.
 *
 * They are sealed with the Keystore key that requires authentication for every use (strong
 * biometrics or the device credential) and is destroyed when a new biometric is enrolled, so they
 * can only be read right after the user confirms it's them. Stored outside backups; wiped on
 * sign-out.
 */
class CredentialVault(
    private val keyProvider: VaultKeyProvider,
    /** Resolved on first use, off the main thread (see [TokenVault]). */
    fileProvider: () -> File,
    ioDispatcher: CoroutineDispatcher,
) {
    constructor(keyProvider: VaultKeyProvider, file: File, ioDispatcher: CoroutineDispatcher) : this(keyProvider, { file }, ioDispatcher)

    // Same file format and locked-key handling as the token vault, in its own file.
    private val store = TokenVault(keyProvider, fileProvider, ioDispatcher)

    suspend fun hasCredentials(): Boolean = store.mode() == TokenVault.Mode.LOCKED

    /** Cipher to authenticate with BiometricPrompt, then pass to [seal]. */
    fun sealCipher(): Cipher = replacingInvalidatedKey { store.lockedSealCipher() }

    suspend fun seal(email: String, password: CharArray, authenticatedCipher: Cipher) {
        store.sealLocked(encode(email, password), authenticatedCipher)
    }

    /** Cipher to authenticate with BiometricPrompt, then pass to [unseal]. */
    suspend fun unsealCipher(): Cipher = store.lockedUnsealCipher()

    suspend fun unseal(authenticatedCipher: Cipher): StoredCredentials = decode(store.unsealLocked(authenticatedCipher))

    /** Deletes the stored credentials and their key (a later [sealCipher] makes a new one). */
    suspend fun clear() {
        store.clear(deleteKeys = false)
        keyProvider.deleteKey(userAuthenticationRequired = true)
    }

    /** After a new biometric enrollment the old key can never be used: start over with a new one. */
    private inline fun <T> replacingInvalidatedKey(block: () -> T): T = try {
        block()
    } catch (_: VaultKeyInvalidatedException) {
        keyProvider.deleteKey(userAuthenticationRequired = true)
        block()
    }

    // "<email length>:<email><password>": no separator can clash with the password's characters.
    private fun encode(email: String, password: CharArray): String = "${email.length}:$email${String(password)}"

    private fun decode(value: String): StoredCredentials {
        val colon = value.indexOf(':')
        val length = value.substring(0, colon.coerceAtLeast(0)).toIntOrNull() ?: throw IOException("Unknown credentials format")
        val start = colon + 1
        return StoredCredentials(value.substring(start, start + length), value.substring(start + length).toCharArray())
    }
}
