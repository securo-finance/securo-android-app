package com.usesecuro.feature.connections.data.remote

import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.isServerBusy
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/connections` with the session token. */
class ConnectionsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun connections(): ConnectionsResult<List<ConnectionDto>> = call { it.connections() }

    suspend fun providers(): ConnectionsResult<List<ProviderDto>> = call { it.providers().providers }

    suspend fun institutions(provider: String, country: String?): ConnectionsResult<InstitutionListDto> = call { it.institutions(provider, country) }

    suspend fun consentUrl(body: ConsentUrlRequestDto): ConnectionsResult<String> = call { it.consentUrl(body).url }

    suspend fun renewalUrl(id: String): ConnectionsResult<String> = call { it.renewalUrl(id).url }

    suspend fun callback(body: CallbackRequestDto): ConnectionsResult<ConnectionDto> = call { it.callback(body) }

    suspend fun sync(id: String): ConnectionsResult<SyncResultDto> = call { it.sync(id) }

    suspend fun updateSettings(id: String, body: ConnectionSettingsUpdateDto): ConnectionsResult<ConnectionDto> = call { it.updateSettings(id, body) }

    suspend fun delete(id: String): ConnectionsResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    /** [path] on the configured server's origin (where Securo's web app is served). */
    suspend fun webUrl(path: String): String? {
        val base = serverConfigDataSource.serverConfig.first()?.baseUrl?.toHttpUrlOrNull() ?: return null
        return base.resolve(path)?.takeIf { it.host == base.host && it.scheme == base.scheme }?.toString()
    }

    private suspend fun <T> call(block: suspend (ConnectionsApi) -> T): ConnectionsResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext ConnectionsResult.Failure(ConnectionsError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(ConnectionsApi::class.java)
        try {
            ConnectionsResult.Success(block(api))
        } catch (exception: HttpException) {
            exception.toFailure()
        } catch (_: SerializationException) {
            ConnectionsResult.Failure(ConnectionsError.SERVER_ERROR)
        } catch (_: IllegalArgumentException) {
            // A date or decimal in the answer that isn't one (NumberFormatException included).
            ConnectionsResult.Failure(ConnectionsError.SERVER_ERROR)
        } catch (exception: IOException) {
            ConnectionsResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> ConnectionsError.UNTRUSTED_CERTIFICATE
                    NetworkFailure.TOO_LARGE -> ConnectionsError.TOO_LARGE
                    else -> ConnectionsError.OFFLINE
                },
            )
        }
    }

    /**
     * Securo answers `{"detail": "..."}`, or `{"detail": {"message", "code"}}` when the user has
     * something to do at the bank. Only refusals carry Securo's (sanitized) text: its 500s quote
     * provider internals.
     */
    private fun HttpException.toFailure(): ConnectionsResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IOException) {
            null
        }
        val text = (detail as? JsonPrimitive)?.contentOrNull
            ?: (detail as? JsonObject)?.get("message")?.let { (it as? JsonPrimitive)?.contentOrNull }
        val code = ((detail as? JsonObject)?.get("code") as? JsonPrimitive)?.contentOrNull
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> if (text == READ_ONLY_ROLE_DETAIL) ConnectionsError.READ_ONLY else ConnectionsError.REJECTED
            HttpStatus.NOT_FOUND -> ConnectionsError.NOT_FOUND
            HttpStatus.CONFLICT -> when (code) {
                CODE_CREDENTIALS_INVALID -> ConnectionsError.NEEDS_RECONNECT
                CODE_NO_ACCOUNTS -> ConnectionsError.NO_ACCOUNTS_SHARED
                CODE_TOKEN_USED -> ConnectionsError.TOKEN_USED
                else -> ConnectionsError.REJECTED
            }
            HTTP_GONE -> ConnectionsError.SESSION_EXPIRED
            // A busy server (Securo 0.23) is temporary: only a plain 503 means "not set up on this server".
            HttpStatus.SERVICE_UNAVAILABLE -> if (isServerBusy()) ConnectionsError.SERVER_ERROR else ConnectionsError.NOT_CONFIGURED
            HttpStatus.BAD_REQUEST, HttpStatus.UNPROCESSABLE_ENTITY -> ConnectionsError.REJECTED
            HttpStatus.UNAUTHORIZED -> ConnectionsError.OFFLINE
            else -> ConnectionsError.SERVER_ERROR
        }
        return ConnectionsResult.Failure(error, text?.takeIf { error == ConnectionsError.REJECTED })
    }

    private companion object {
        const val HTTP_GONE = 410
        const val CODE_CREDENTIALS_INVALID = "credentials_invalid"
        const val CODE_NO_ACCOUNTS = "no_accounts_linked"
        const val CODE_TOKEN_USED = "setup_token_used"
    }
}
