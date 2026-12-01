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

/** Talks to `/api/rules` with the session token. */
class RulesRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun list(): RulesResult<List<RuleDto>> = call { it.list() }

    suspend fun create(body: JsonObject): RulesResult<RuleDto> = call { it.create(body) }

    suspend fun update(id: String, body: JsonObject): RulesResult<RuleDto> = call { it.update(id, body) }

    suspend fun delete(id: String): RulesResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun preview(body: JsonObject): RulesResult<RulePreviewDto> = call { it.preview(body) }

    suspend fun applyAll(): RulesResult<Int> = call { it.applyAll().applied }

    suspend fun scanForTransfers(): RulesResult<Int> = call { it.detectTransfers().pairsCreated }

    suspend fun export(): RulesResult<ByteArray> = call { api -> api.export().use { it.bytesAtMost(DEFAULT_DOWNLOAD_LIMIT_BYTES) } }

    suspend fun import(body: JsonObject): RulesResult<ImportResultDto> = call { it.import(body) }

    suspend fun packs(): RulesResult<List<RulePackDto>> = call { it.packs() }

    suspend fun installPack(code: String, createMissingCategories: Boolean): RulesResult<PackInstallDto> =
        call { it.installPack(code, createMissingCategories) }

    private suspend fun <T> call(block: suspend (RulesApi) -> T): RulesResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext RulesResult.Failure(RulesError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(RulesApi::class.java)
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

    /** Securo answers with `{"detail": "…"}`, or a list of validation errors (422). */
    private fun HttpException.toFailure(): RulesResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val text = (detail as? JsonPrimitive)?.contentOrNull
            ?: runCatching { (detail as? JsonArray)?.firstOrNull()?.jsonObject?.get("msg")?.jsonPrimitive?.contentOrNull }.getOrNull()
        val error = when (code()) {
            HttpStatus.CONFLICT -> RulesError.DUPLICATE_NAME
            HttpStatus.FORBIDDEN -> if (text == READ_ONLY_ROLE_DETAIL) RulesError.READ_ONLY else RulesError.REJECTED
            HttpStatus.NOT_FOUND -> RulesError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.UNPROCESSABLE_ENTITY -> RulesError.REJECTED
            HttpStatus.UNAUTHORIZED -> RulesError.OFFLINE
            else -> RulesError.SERVER_ERROR
        }
        return RulesResult.Failure(error, text)
    }
}
