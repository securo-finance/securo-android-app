package com.usesecuro.core.datastore

import androidx.datastore.core.DataStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

/**
 * The user's workspaces as the server last listed them (Securo's JSON), so the switcher works
 * offline. Encrypted like the other DataStore files; cleared on sign-out.
 */
interface WorkspacesCacheDataSource {
    suspend fun read(): String?

    suspend fun write(json: String?)
}

@Serializable
internal data class StoredWorkspaces(val json: String? = null)

@Singleton
internal class EncryptedWorkspacesCacheDataSource @Inject constructor(
    private val store: DataStore<StoredWorkspaces>,
) : WorkspacesCacheDataSource {
    override suspend fun read(): String? = store.data.first().json

    override suspend fun write(json: String?) {
        store.updateData { StoredWorkspaces(json) }
    }
}
