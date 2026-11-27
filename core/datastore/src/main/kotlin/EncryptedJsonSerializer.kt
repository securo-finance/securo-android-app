package com.usesecuro.core.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.crypto.tink.Aead
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException

/**
 * DataStore serializer that stores `T` as JSON encrypted with Tink AES-256-GCM (spec section 8,
 * STORAGE-1). [associatedData] binds the ciphertext to one file, so files cannot be swapped.
 */
internal class EncryptedJsonSerializer<T>(
    private val aead: () -> Aead,
    private val serializer: KSerializer<T>,
    private val associatedData: ByteArray,
    override val defaultValue: T,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : Serializer<T> {

    override suspend fun readFrom(input: InputStream): T {
        val ciphertext = input.readBytes()
        if (ciphertext.isEmpty()) return defaultValue
        return try {
            val plaintext = aead().decrypt(ciphertext, associatedData)
            json.decodeFromString(serializer, plaintext.decodeToString())
        } catch (exception: GeneralSecurityException) {
            throw CorruptionException("Cannot decrypt stored data", exception)
        } catch (exception: SerializationException) {
            throw CorruptionException("Cannot parse stored data", exception)
        }
    }

    override suspend fun writeTo(t: T, output: OutputStream) {
        val plaintext = json.encodeToString(serializer, t).encodeToByteArray()
        withContext(Dispatchers.IO) {
            output.write(aead().encrypt(plaintext, associatedData))
        }
    }
}
