package com.usesecuro.core.security.vault

import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.AEADBadTagException

class TokenVaultTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val keys = InMemoryVaultKeyProvider()
    private val file: File by lazy { File(folder.root, "vault/session.bin") }
    private val vault by lazy { TokenVault(keys, file, Dispatchers.Unconfined) }

    @Test
    fun emptyUntilSomethingIsSealed() = runTest {
        assertEquals(TokenVault.Mode.EMPTY, vault.mode())
    }

    @Test
    fun unlockedTokenRoundTrips() = runTest {
        vault.sealUnlocked(TOKEN)

        assertEquals(TokenVault.Mode.UNLOCKED, vault.mode())
        assertEquals(TOKEN, vault.unsealUnlocked())
    }

    @Test
    fun lockedTokenRoundTripsThroughAuthenticatedCiphers() = runTest {
        vault.sealLocked(TOKEN, vault.lockedSealCipher())

        assertEquals(TokenVault.Mode.LOCKED, vault.mode())
        assertEquals(TOKEN, vault.unsealLocked(vault.lockedUnsealCipher()))
    }

    @Test
    fun tokenIsNotStoredInPlaintext() = runTest {
        vault.sealUnlocked(TOKEN)

        assertFalse(file.readBytes().decodeToString().contains(TOKEN))
    }

    @Test(expected = AEADBadTagException::class)
    fun tamperedCiphertextIsRejected() = runTest {
        vault.sealUnlocked(TOKEN)
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x01).toByte()
        file.writeBytes(bytes)

        vault.unsealUnlocked()
    }

    @Test
    fun resealingReplacesTheToken() = runTest {
        vault.sealUnlocked("old")
        vault.sealLocked(TOKEN, vault.lockedSealCipher())

        assertEquals(TokenVault.Mode.LOCKED, vault.mode())
        assertEquals(TOKEN, vault.unsealLocked(vault.lockedUnsealCipher()))
    }

    @Test
    fun clearRemovesTokenAndKeys() = runTest {
        vault.sealUnlocked(TOKEN)
        val keyBefore = keys.key(userAuthenticationRequired = false)

        vault.clear()

        assertEquals(TokenVault.Mode.EMPTY, vault.mode())
        assertFalse(keyBefore == keys.key(userAuthenticationRequired = false))
    }

    private companion object {
        const val TOKEN = "header.payload.signature"
    }
}
