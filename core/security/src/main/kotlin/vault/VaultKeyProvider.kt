package com.usesecuro.core.security.vault

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject

/** AES-256-GCM keys for the token vault. */
interface VaultKeyProvider {
    /**
     * Returns the key, creating it on first use.
     *
     * @param userAuthenticationRequired the key can only be used right after BiometricPrompt
     * authenticates a `CryptoObject` for it (app lock on).
     */
    fun key(userAuthenticationRequired: Boolean): SecretKey

    fun deleteKeys()

    /** Deletes one key; the next [key] call creates a new one. */
    fun deleteKey(userAuthenticationRequired: Boolean)
}

/**
 * Non-exportable Android Keystore keys, in StrongBox when the device has one (spec section 8,
 * CRYPTO-2 and AUTH-2).
 */
internal class KeystoreVaultKeyProvider @Inject constructor() : VaultKeyProvider {

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    override fun key(userAuthenticationRequired: Boolean): SecretKey {
        val alias = alias(userAuthenticationRequired)
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        return try {
            generate(alias, userAuthenticationRequired, strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            generate(alias, userAuthenticationRequired, strongBox = false)
        }
    }

    override fun deleteKeys() {
        listOf(false, true).forEach(::deleteKey)
    }

    override fun deleteKey(userAuthenticationRequired: Boolean) {
        val alias = alias(userAuthenticationRequired)
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }

    private fun generate(
        alias: String,
        userAuthenticationRequired: Boolean,
        strongBox: Boolean
    ): SecretKey {
        // The token vault's key opens without a prompt on purpose (no app lock); the saved password's
        // key asks for BiometricPrompt on every use (userAuthenticationRequired).
        val spec = KeyGenParameterSpec.Builder( // NOSONAR
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setIsStrongBoxBacked(strongBox)
            .apply { if (userAuthenticationRequired) requireAuthenticationForEveryUse() }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
    }

    private fun KeyGenParameterSpec.Builder.requireAuthenticationForEveryUse() {
        setUserAuthenticationRequired(true)
        // Enrolling a new fingerprint or face destroys the key, so someone who adds their own
        // biometric to an unlocked phone still cannot open Securo.
        setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
        } else {
            // API 29: -1 means "authenticate every use", biometrics only.
            @Suppress("DEPRECATION")
            setUserAuthenticationValidityDurationSeconds(-1)
        }
    }

    private fun alias(userAuthenticationRequired: Boolean) =
        if (userAuthenticationRequired) "securo.vault.token.locked" else "securo.vault.token"

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_SIZE_BITS = 256
    }
}
