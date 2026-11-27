package com.usesecuro.core.testing.security

import com.usesecuro.core.security.vault.VaultKeyProvider
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Software AES keys standing in for the Android Keystore in JVM tests. Keys that "require user
 * authentication" work without a prompt here; that part is covered on devices only.
 */
class InMemoryVaultKeyProvider : VaultKeyProvider {
    private val keys = mutableMapOf<Boolean, SecretKey>()

    override fun key(userAuthenticationRequired: Boolean): SecretKey =
        keys.getOrPut(userAuthenticationRequired) {
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        }

    override fun deleteKeys() = keys.clear()

    override fun deleteKey(userAuthenticationRequired: Boolean) {
        keys.remove(userAuthenticationRequired)
    }
}
