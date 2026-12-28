package com.usesecuro.core.datastore

import androidx.datastore.core.DataStore
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class ServerConfigPreferences(
    val server: StoredServer? = null,
) {
    @Serializable
    data class StoredServer(
        val baseUrl: String,
        /** Absent from files written before custom headers existed. */
        val customHeaders: List<StoredHeader> = emptyList(),
    )

    /** The value is a secret: [toString] never prints it. */
    @Serializable
    data class StoredHeader(val name: String, val value: String) {
        override fun toString(): String = "StoredHeader(name=$name, value=██)"
    }
}

/** The configured Securo server. */
interface ServerConfigDataSource {
    /** `null` until onboarding finishes. */
    val serverConfig: Flow<ServerConfig?>

    suspend fun setServerConfig(config: ServerConfig)

    suspend fun clear()
}

/** Stored encrypted (Tink AES-256-GCM, Keystore-wrapped key) outside of backups. */
@Singleton
internal class EncryptedServerConfigDataSource @Inject constructor(
    private val dataStore: DataStore<ServerConfigPreferences>,
) : ServerConfigDataSource {
    override val serverConfig: Flow<ServerConfig?> = dataStore.data.map { preferences ->
        preferences.server?.let {
            ServerConfig(
                baseUrl = it.baseUrl,
                customHeaders = it.customHeaders.map { header -> CustomHeader(header.name, header.value) },
            )
        }
    }

    override suspend fun setServerConfig(config: ServerConfig) {
        dataStore.updateData {
            ServerConfigPreferences(
                server = ServerConfigPreferences.StoredServer(
                    baseUrl = config.baseUrl,
                    customHeaders = config.customHeaders.map { ServerConfigPreferences.StoredHeader(it.name, it.value) },
                ),
            )
        }
    }

    override suspend fun clear() {
        dataStore.updateData { ServerConfigPreferences() }
    }
}
