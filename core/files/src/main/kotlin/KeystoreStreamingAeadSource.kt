package com.usesecuro.core.files

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.core.content.edit
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException

/**
 * The key of [EncryptedFileStore] on the device: a Tink streaming keyset (AES256-GCM-HKDF, 4 KB
 * segments) in its own preferences, wrapped by a non-exportable Android Keystore key, so a copy
 * of the files is useless off the device (spec section 8). Loaded on first use, which is always
 * inside the store's IO dispatcher (Keystore calls are slow), never when Hilt builds it.
 *
 * When the keyset definitely can't be opened any more (the Keystore lost or invalidated its key,
 * or the stored keyset is unreadable: [isKeyGone]), it starts over with a new one: files encrypted
 * with the old key then read as [FileProblem.LOST], and new ones can still be kept. Any other
 * failure is thrown, so the operation fails now and the next one tries the key again.
 */
internal class KeystoreStreamingAeadSource(private val context: Context) : StreamingAeadSource {
    @Volatile
    private var aead: StreamingAead? = null

    override fun streamingAead(): StreamingAead = aead ?: synchronized(this) { aead ?: load().also { aead = it } }

    private fun load(): StreamingAead {
        StreamingAeadConfig.register()
        // The Keystore can fail once for a moment (busy, just unlocked): try again before giving
        // up, and start over (losing every file the key encrypted) only when the key is gone.
        return try {
            build()
        } catch (first: Exception) {
            if (isKeyGone(first)) return startOver()
            try {
                build()
            } catch (second: Exception) {
                if (isKeyGone(second)) startOver() else throw second
            }
        }
    }

    private fun startOver(): StreamingAead {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit(commit = true) { clear() }
        try {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(MASTER_KEY_ALIAS)
        } catch (_: GeneralSecurityException) {
            // Nothing to delete, or the Keystore refuses: Tink makes or reuses its key.
        } catch (_: IOException) {
            // As above.
        }
        return build()
    }

    private fun build(): StreamingAead = AndroidKeysetManager.Builder()
        .withSharedPref(context, KEYSET_NAME, PREFERENCES)
        .withKeyTemplate(KeyTemplates.get(KEY_TEMPLATE))
        .withMasterKeyUri("android-keystore://$MASTER_KEY_ALIAS")
        .build()
        .keysetHandle
        .getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)

    private companion object {
        const val KEYSET_NAME = "securo_files_keyset"
        const val PREFERENCES = "securo_files_keyset_prefs"
        const val MASTER_KEY_ALIAS = "securo_files_master_key"
        const val KEY_TEMPLATE = "AES256_GCM_HKDF_4KB"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}

/**
 * Whether [error] (or a cause) says the keyset can never be opened again: the Keystore key was
 * invalidated or can't be recovered, the keyset doesn't decrypt with it, or its bytes don't parse.
 * Anything else (a busy Keystore, a provider hiccup) may pass, so the keyset is kept.
 */
internal fun isKeyGone(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(MAX_CAUSES).any {
    it is KeyPermanentlyInvalidatedException ||
        it is UnrecoverableKeyException ||
        it is AEADBadTagException ||
        it.javaClass.name == INVALID_PROTOCOL_BUFFER
}

/** Protobuf's parse failure, by name: protobuf isn't on this module's compile classpath. */
private const val INVALID_PROTOCOL_BUFFER = "com.google.protobuf.InvalidProtocolBufferException"

/** Cause chains are short; this only guards against a cycle. */
private const val MAX_CAUSES = 10
