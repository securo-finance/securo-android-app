package com.usesecuro.core.testing.files

import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import com.usesecuro.core.files.EncryptedFileStore
import com.usesecuro.core.files.StreamingAeadSource
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher

/** The device's file key, but from a cleartext keyset made for the test (JVM tests have no Keystore). */
fun testStreamingAeadSource(): StreamingAeadSource {
    StreamingAeadConfig.register()
    val aead = KeysetHandle.newBuilder().addEntry(KeysetHandle.generateEntryFromParameters(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB).withRandomId().makePrimary()).build()
        .getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
    return StreamingAeadSource { aead }
}

/** An [EncryptedFileStore] under [root] with a test key. */
fun testEncryptedFileStore(root: File, ioDispatcher: CoroutineDispatcher): EncryptedFileStore =
    EncryptedFileStore(root = { root }, keys = testStreamingAeadSource(), ioDispatcher = ioDispatcher)
