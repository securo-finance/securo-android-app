package com.usesecuro.core.datastore

import androidx.datastore.core.DataStore
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The server and its custom headers survive being written as JSON and read back. */
class ServerConfigDataSourceTest {

    private val server = ServerConfig("https://securo.example/", listOf(CustomHeader("X-Key", "s3cret")))

    @Test
    fun aFileWrittenBeforeCustomHeadersStillLoads() = runTest {
        val store = JsonDataStore("""{"server":{"baseUrl":"https://securo.example/"}}""")

        assertEquals(ServerConfig("https://securo.example/"), EncryptedServerConfigDataSource(store).serverConfig.first())
    }

    @Test
    fun headersAreReadBackByTheNextStart() = runTest {
        val store = JsonDataStore()
        EncryptedServerConfigDataSource(store).setServerConfig(server)

        assertEquals(server, EncryptedServerConfigDataSource(JsonDataStore(store.file.value)).serverConfig.first())
    }

    @Test
    fun forgettingTheServerForgetsItsHeaders() = runTest {
        val store = JsonDataStore()
        val source = EncryptedServerConfigDataSource(store)
        source.setServerConfig(server)

        source.clear()

        assertNull(source.serverConfig.first())
        assertFalse("s3cret" in store.file.value)
    }

    @Test
    fun printingTheStoredServerNeverShowsAValue() = runTest {
        val store = JsonDataStore()
        EncryptedServerConfigDataSource(store).setServerConfig(server)

        assertFalse("s3cret" in store.data.first().toString())
    }

    /** A DataStore over one JSON string, as the encrypted file holds it once decrypted. */
    private class JsonDataStore(initial: String = "{}") : DataStore<ServerConfigPreferences> {
        val file = MutableStateFlow(initial)

        override val data: Flow<ServerConfigPreferences> = file.map { Json.decodeFromString(ServerConfigPreferences.serializer(), it) }

        override suspend fun updateData(transform: suspend (t: ServerConfigPreferences) -> ServerConfigPreferences): ServerConfigPreferences {
            val updated = transform(data.first())
            file.value = Json.encodeToString(ServerConfigPreferences.serializer(), updated)
            return updated
        }
    }
}
