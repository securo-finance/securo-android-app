package com.usesecuro.feature.rules.data.remote

import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.DEFAULT_DOWNLOAD_LIMIT_BYTES
import com.usesecuro.core.network.bytesAtMost
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/reconciliation` with the session token. */
class MatchingRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun sets(): RulesResult<List<MatchingSetDto>> = call { it.sets() }

    suspend fun create(body: JsonObject): RulesResult<MatchRuleDto> = call { it.create(body) }

    suspend fun update(node: String, id: String, body: JsonObject): RulesResult<MatchRuleDto> = call { it.update(node, id, body) }

    suspend fun reorder(node: String, body: JsonObject): RulesResult<List<MatchRuleDto>> = call { it.reorder(node, body) }

    suspend fun delete(node: String, id: String): RulesResult<Unit> = call { api ->
        val response = api.delete(node, id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun reset(node: String, id: String): RulesResult<Unit> = call { api ->
        val response = api.reset(node, id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun export(node: String): RulesResult<ByteArray> = call { api -> api.export(node).use { it.bytesAtMost(DEFAULT_DOWNLOAD_LIMIT_BYTES) } }

    suspend fun import(node: String, body: JsonObject): RulesResult<MatchImportDto> = call { it.import(node, body) }

    suspend fun suggestions(): RulesResult<List<SuggestionDto>> = call { it.suggestions() }

    suspend fun accept(id: String): RulesResult<SuggestionDto> = call { it.accept(id) }

    suspend fun decline(id: String): RulesResult<SuggestionDto> = call { it.decline(id) }

    suspend fun history(limit: Int): RulesResult<List<MatchEventDto>> = call { it.history(limit) }

    private suspend fun <T> call(block: suspend (MatchingApi) -> T): RulesResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext RulesResult.Failure(RulesError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(MatchingApi::class.java)
        try {
            RulesResult.Success(block(api))
        } catch (exception: HttpException) {
            exception.toFailure()
        } catch (_: SerializationException) {
            RulesResult.Failure(RulesError.SERVER_ERROR)
        } catch (exception: IOException) {
            RulesResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> RulesError.UNTRUSTED_CERTIFICATE
                    NetworkFailure.TOO_LARGE -> RulesError.TOO_LARGE
                    else -> RulesError.OFFLINE
                },
            )
        }
    }

    /**
     * Securo explains refusals as `{"detail": {"code": …, "message": …}}` (e.g. a link on an
     * approximate amount without a single candidate), or plain text.
     */
    private fun HttpException.toFailure(): RulesResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val text = (detail as? JsonPrimitive)?.contentOrNull
            ?: runCatching { (detail as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull }.getOrNull()
            ?: runCatching { (detail as? JsonArray)?.firstOrNull()?.jsonObject?.get("msg")?.jsonPrimitive?.contentOrNull }.getOrNull()
        val error = when (code()) {
            HttpStatus.CONFLICT -> RulesError.REJECTED
            HttpStatus.FORBIDDEN -> if (text == READ_ONLY_ROLE_DETAIL) RulesError.READ_ONLY else RulesError.REJECTED
            HttpStatus.NOT_FOUND -> RulesError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.UNPROCESSABLE_ENTITY -> RulesError.REJECTED
            HttpStatus.UNAUTHORIZED -> RulesError.OFFLINE
            else -> RulesError.SERVER_ERROR
        }
        return RulesResult.Failure(error, text)
    }
}
