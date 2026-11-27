package com.usesecuro.feature.connections.repository

import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.connections.data.remote.CallbackRequestDto
import com.usesecuro.feature.connections.data.remote.ConnectionDto
import com.usesecuro.feature.connections.data.remote.ConnectionSettingsUpdateDto
import com.usesecuro.feature.connections.data.remote.ConnectionsRemoteDataSource
import com.usesecuro.feature.connections.data.remote.ConsentUrlRequestDto
import com.usesecuro.feature.connections.data.remote.FlowParamsDto
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettings
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettingsChange
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.repositoryapi.Institution
import com.usesecuro.feature.connections.repositoryapi.InstitutionList
import com.usesecuro.feature.connections.repositoryapi.PayeeSource
import com.usesecuro.feature.connections.repositoryapi.SyncOutcome
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import java.net.URISyntaxException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bank connections straight from the server. Nothing is written to the device: what a connection
 * brings (accounts, transactions, holdings) arrives through the sync each change here requests.
 * Securo's answers go to no table, so the calls aren't tracked as sync activity.
 */
@Singleton
internal class ServerConnectionsRepository @Inject constructor(
    private val remote: ConnectionsRemoteDataSource,
    private val syncRequester: SyncRequester,
) : ConnectionsRepository {

    /** Connection ids of the last list, to notice one finished on the web (`null` before the first). */
    private var knownIds: Set<String>? = null

    private val saved = MutableSharedFlow<BankConnection>(extraBufferCapacity = 1)
    override val settingsSaved: SharedFlow<BankConnection> = saved.asSharedFlow()

    override suspend fun connections(): ConnectionsResult<List<BankConnection>> = when (val result = remote.connections()) {
        is ConnectionsResult.Failure -> result
        is ConnectionsResult.Success -> {
            val list = result.value.map { it.toModel() }
            val ids = list.mapTo(HashSet()) { it.id }
            val previous = knownIds
            knownIds = ids
            // A bank connected in the browser brings accounts and transactions the device lacks.
            if (previous != null && !previous.containsAll(ids)) syncRequester.requestSync()
            ConnectionsResult.Success(list)
        }
    }

    override suspend fun providers(): ConnectionsResult<List<BankProvider>> = when (val result = remote.providers()) {
        is ConnectionsResult.Failure -> result
        is ConnectionsResult.Success -> ConnectionsResult.Success(
            result.value.map {
                BankProvider(
                    name = it.name,
                    displayName = it.displayName ?: it.name,
                    flow = ConnectFlow.fromServer(it.flowType),
                    configured = it.configured,
                    supportsAssetSync = it.supportsAssetSync,
                )
            },
        )
    }

    override suspend fun institutions(provider: String, country: String?): ConnectionsResult<InstitutionList> =
        when (val result = remote.institutions(provider, country)) {
            is ConnectionsResult.Failure -> result
            is ConnectionsResult.Success -> ConnectionsResult.Success(
                InstitutionList(
                    countries = result.value.countries,
                    institutions = result.value.institutions.map {
                        Institution(it.name, it.displayName?.takeIf(String::isNotBlank) ?: it.name, it.country, it.maxConsentDays)
                    },
                ),
            )
        }

    override suspend fun consentUrl(provider: String, country: String, institution: Institution, syncAssets: Boolean?): ConnectionsResult<String> {
        val body = ConsentUrlRequestDto(
            provider = provider,
            flowParams = FlowParamsDto(country, institution.name, institution.maxConsentDays, syncAssets),
        )
        return remote.consentUrl(body).secureUrl()
    }

    override suspend fun renewalUrl(connectionId: String): ConnectionsResult<String> = remote.renewalUrl(connectionId).secureUrl()

    override suspend fun connectWithToken(provider: String, token: String, syncAssets: Boolean?, reconnectId: String?): ConnectionsResult<BankConnection> {
        val clean = token.trim()
        if (clean.isEmpty()) return ConnectionsResult.Failure(ConnectionsError.REJECTED)
        val body = CallbackRequestDto(code = clean, provider = provider, syncAssets = syncAssets.takeIf { reconnectId == null }, reconnectConnectionId = reconnectId)
        return when (val result = remote.callback(body)) {
            is ConnectionsResult.Failure -> result
            is ConnectionsResult.Success -> {
                val connection = result.value.toModel()
                knownIds = knownIds?.plus(connection.id)
                syncRequester.requestSync()
                ConnectionsResult.Success(connection)
            }
        }
    }

    override suspend fun syncNow(connectionId: String): ConnectionsResult<SyncOutcome> = when (val result = remote.sync(connectionId)) {
        is ConnectionsResult.Failure -> result
        is ConnectionsResult.Success -> {
            syncRequester.requestSync()
            val dto = result.value
            ConnectionsResult.Success(SyncOutcome(dto.connection().toModel(), dto.mergedCount, rateLimited = dto.syncOutcome == RATE_LIMITED))
        }
    }

    override suspend fun settings(connectionId: String): ConnectionsResult<ConnectionSettings> {
        val connection = when (val result = remote.connections()) {
            is ConnectionsResult.Failure -> return result
            is ConnectionsResult.Success -> result.value.firstOrNull { it.id == connectionId }
                ?: return ConnectionsResult.Failure(ConnectionsError.NOT_FOUND)
        }
        // Without the providers the holdings switch stays hidden, as for a provider without holdings.
        val supportsAssetSync = (remote.providers() as? ConnectionsResult.Success)?.value
            ?.firstOrNull { it.name == connection.provider }?.supportsAssetSync == true
        return ConnectionsResult.Success(connection.toSettings(supportsAssetSync))
    }

    override suspend fun updateSettings(connectionId: String, change: ConnectionSettingsChange): ConnectionsResult<BankConnection> {
        val body = ConnectionSettingsUpdateDto(
            // Securo trims it and stores a blank one as no name.
            displayName = change.displayName?.trim(),
            payeeSource = change.payeeSource?.serverValue,
            importPending = change.importPending,
            syncAssets = change.syncAssets,
        )
        return when (val result = remote.updateSettings(connectionId, body)) {
            is ConnectionsResult.Failure -> result
            is ConnectionsResult.Success -> {
                val connection = result.value.toModel()
                if (change.affectsImports) syncRequester.requestSync()
                saved.tryEmit(connection)
                ConnectionsResult.Success(connection)
            }
        }
    }

    override suspend fun disconnect(connectionId: String): ConnectionsResult<Unit> {
        val result = remote.delete(connectionId)
        if (result is ConnectionsResult.Success) {
            knownIds = knownIds?.minus(connectionId)
            syncRequester.requestSync()
        }
        return result
    }

    override suspend fun webAccountsUrl(): String? = remote.webUrl(WEB_ACCOUNTS_PATH)

    private companion object {
        const val RATE_LIMITED = "rate_limited"
        const val WEB_ACCOUNTS_PATH = "/accounts"
    }
}

/** The bank's page opens in the browser: only an `https` address is accepted. */
private fun ConnectionsResult<String>.secureUrl(): ConnectionsResult<String> = when (this) {
    is ConnectionsResult.Failure -> this
    is ConnectionsResult.Success -> if (isHttps(value)) this else ConnectionsResult.Failure(ConnectionsError.SERVER_ERROR)
}

private fun isHttps(url: String): Boolean = try {
    val uri = URI(url)
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
} catch (_: URISyntaxException) {
    false
}

internal fun ConnectionDto.toModel(): BankConnection {
    val name = displayName?.takeIf(String::isNotBlank)
        ?: institutions.singleOrNull()?.name
        ?: institutionName
    return BankConnection(
        id = id,
        provider = provider,
        name = name,
        institutionCount = institutions.size,
        status = ConnectionStatus.fromServer(status),
        lastSyncAt = lastSyncAt?.let(::parseInstant),
    )
}

/** Securo's settings with its defaults: payees picked automatically, pending and holdings imported. */
internal fun ConnectionDto.toSettings(supportsAssetSync: Boolean): ConnectionSettings {
    val values = settings ?: JsonObject(emptyMap())
    fun flag(key: String): Boolean = (values[key] as? JsonPrimitive)?.booleanOrNull ?: true
    return ConnectionSettings(
        connection = toModel(),
        displayName = displayName.orEmpty(),
        institutionName = institutions.singleOrNull()?.name ?: institutionName,
        payeeSource = PayeeSource.fromServer((values[PAYEE_SOURCE] as? JsonPrimitive)?.contentOrNull),
        importPending = flag(IMPORT_PENDING),
        syncAssets = flag(SYNC_ASSETS),
        supportsAssetSync = supportsAssetSync,
    )
}

private const val PAYEE_SOURCE = "payee_source"
private const val IMPORT_PENDING = "import_pending"
private const val SYNC_ASSETS = "sync_assets"

/** Securo's timestamps, with an offset or (older rows) without one, read as UTC. */
internal fun parseInstant(text: String): Long? = try {
    OffsetDateTime.parse(text).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}
