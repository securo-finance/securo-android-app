package com.usesecuro.core.testing.datastore

import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.ServerConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeServerConfigDataSource(initial: ServerConfig? = null) : ServerConfigDataSource {
    override val serverConfig: StateFlow<ServerConfig?> = MutableStateFlow(initial)

    override suspend fun setServerConfig(config: ServerConfig) {
        (serverConfig as MutableStateFlow).value = config
    }

    override suspend fun clear() {
        (serverConfig as MutableStateFlow).value = null
    }
}
