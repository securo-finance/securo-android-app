package com.usesecuro.feature.connections.testing

import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettings
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettingsChange
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.repositoryapi.Institution
import com.usesecuro.feature.connections.repositoryapi.InstitutionList
import com.usesecuro.feature.connections.repositoryapi.PayeeSource
import com.usesecuro.feature.connections.repositoryapi.SyncOutcome
import kotlinx.coroutines.flow.MutableSharedFlow

/** Answers with the results set on it and records every change. */
class FakeConnectionsRepository : ConnectionsRepository {
    var connectionsResult: ConnectionsResult<List<BankConnection>> = ConnectionsResult.Success(emptyList())
    var providersResult: ConnectionsResult<List<BankProvider>> = ConnectionsResult.Success(listOf(SIMPLEFIN, ENABLE_BANKING, PLUGGY))
    var institutionsResult: (country: String?) -> ConnectionsResult<InstitutionList> = { country ->
        ConnectionsResult.Success(
            InstitutionList(
                countries = listOf("FI", "DE"),
                institutions = if (country == null) emptyList() else listOf(institution("Nordea", country), institution("OP", country)),
            ),
        )
    }
    var urlResult: ConnectionsResult<String> = ConnectionsResult.Success("https://bank.example/consent")
    var tokenResult: ConnectionsResult<BankConnection>? = null
    var syncResult: ConnectionsResult<SyncOutcome>? = null
    var disconnectResult: ConnectionsResult<Unit> = ConnectionsResult.Success(Unit)
    var webUrl: String? = "https://securo.example/accounts"
    var settingsResult: ConnectionsResult<ConnectionSettings> = ConnectionsResult.Success(settings(connection("c1")))
    var updateResult: ConnectionsResult<BankConnection>? = null
    override val settingsSaved = MutableSharedFlow<BankConnection>(extraBufferCapacity = 1)

    var listCalls = 0
    val consents = mutableListOf<Pair<String, Institution>>()
    val renewals = mutableListOf<String>()
    val tokens = mutableListOf<Triple<String, String, String?>>()
    val synced = mutableListOf<String>()
    val disconnected = mutableListOf<String>()
    val settingsChanges = mutableListOf<Pair<String, ConnectionSettingsChange>>()

    override suspend fun connections(): ConnectionsResult<List<BankConnection>> {
        listCalls++
        return connectionsResult
    }

    override suspend fun providers(): ConnectionsResult<List<BankProvider>> = providersResult

    override suspend fun institutions(provider: String, country: String?): ConnectionsResult<InstitutionList> = institutionsResult(country)

    override suspend fun consentUrl(provider: String, country: String, institution: Institution, syncAssets: Boolean?): ConnectionsResult<String> {
        consents += country to institution
        return urlResult
    }

    override suspend fun renewalUrl(connectionId: String): ConnectionsResult<String> {
        renewals += connectionId
        return urlResult
    }

    override suspend fun connectWithToken(provider: String, token: String, syncAssets: Boolean?, reconnectId: String?): ConnectionsResult<BankConnection> {
        tokens += Triple(provider, token, reconnectId)
        return tokenResult ?: ConnectionsResult.Success(connection(reconnectId ?: "new", provider = provider))
    }

    override suspend fun syncNow(connectionId: String): ConnectionsResult<SyncOutcome> {
        synced += connectionId
        return syncResult ?: ConnectionsResult.Success(SyncOutcome(connection(connectionId), mergedCount = 0, rateLimited = false))
    }

    override suspend fun disconnect(connectionId: String): ConnectionsResult<Unit> {
        disconnected += connectionId
        return disconnectResult
    }

    override suspend fun settings(connectionId: String): ConnectionsResult<ConnectionSettings> = settingsResult

    override suspend fun updateSettings(connectionId: String, change: ConnectionSettingsChange): ConnectionsResult<BankConnection> {
        settingsChanges += connectionId to change
        val result = updateResult ?: ConnectionsResult.Success(connection(connectionId, name = change.displayName?.takeIf(String::isNotBlank) ?: "Bank $connectionId"))
        if (result is ConnectionsResult.Success) settingsSaved.tryEmit(result.value)
        return result
    }

    override suspend fun webAccountsUrl(): String? = webUrl

    companion object {
        val SIMPLEFIN = BankProvider("simplefin", "SimpleFIN", ConnectFlow.TOKEN, configured = true, supportsAssetSync = true)
        val ENABLE_BANKING = BankProvider("enable_banking", "Enable Banking", ConnectFlow.OAUTH, configured = true, supportsAssetSync = false)
        val PLUGGY = BankProvider("pluggy", "Pluggy", ConnectFlow.WIDGET, configured = true, supportsAssetSync = true)

        fun connection(
            id: String,
            name: String = "Bank $id",
            provider: String = "simplefin",
            status: ConnectionStatus = ConnectionStatus.ACTIVE,
        ) = BankConnection(id = id, provider = provider, name = name, institutionCount = 1, status = status, lastSyncAt = 0L)

        fun settings(
            connection: BankConnection,
            displayName: String = "",
            payeeSource: PayeeSource = PayeeSource.AUTO,
            importPending: Boolean = true,
            syncAssets: Boolean = true,
            supportsAssetSync: Boolean = true,
        ) = ConnectionSettings(connection, displayName, connection.name, payeeSource, importPending, syncAssets, supportsAssetSync)

        fun institution(name: String, country: String = "FI") = Institution(name = name, displayName = name, country = country, maxConsentDays = 90)
    }
}
