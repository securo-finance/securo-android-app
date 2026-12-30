package com.usesecuro.core.datastore

import androidx.datastore.core.DataStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable

/**
 * A single sign-on left in the browser. [codeVerifier] proves this app started it (PKCE, RFC 7636)
 * and only works on [serverUrl].
 */
@Serializable
data class SingleSignOnAttempt(
    val serverUrl: String,
    val codeVerifier: String,
) {
    override fun toString(): String = "SingleSignOnAttempt(serverUrl=$serverUrl, codeVerifier=██)"
}

@Serializable
internal data class StoredSingleSignOn(
    val attempt: SingleSignOnAttempt? = null,
)

/** The attempt in progress, kept on disk because Android may close the app while the browser is open. */
interface SingleSignOnDataSource {
    /** Keeps [attempt], replacing one that never came back. */
    suspend fun start(attempt: SingleSignOnAttempt)

    /** The attempt in progress, removed as it is read: it answers a single return. `null` if there is none. */
    suspend fun take(): SingleSignOnAttempt?
}

/** Stored encrypted, outside of backups, like the server's address ([EncryptedServerConfigDataSource]). */
@Singleton
internal class EncryptedSingleSignOnDataSource @Inject constructor(
    private val dataStore: DataStore<StoredSingleSignOn>,
) : SingleSignOnDataSource {
    override suspend fun start(attempt: SingleSignOnAttempt) {
        dataStore.updateData { StoredSingleSignOn(attempt) }
    }

    override suspend fun take(): SingleSignOnAttempt? {
        var taken: SingleSignOnAttempt? = null
        dataStore.updateData { stored ->
            taken = stored.attempt
            StoredSingleSignOn()
        }
        return taken
    }
}
