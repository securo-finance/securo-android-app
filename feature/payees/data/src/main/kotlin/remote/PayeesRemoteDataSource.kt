package com.usesecuro.feature.payees.data.remote

import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/payees` with the session token. */
class PayeesRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun list(): PayeesResult<List<PayeeDto>> = call { it.list() }

    suspend fun create(body: JsonObject): PayeesResult<PayeeDto> = call { it.create(body) }

    suspend fun update(id: String, body: JsonObject): PayeesResult<PayeeDto> =
        call { it.update(id, body) }

    /** One payee through its own endpoint (clearer errors), several through bulk delete. */
    suspend fun delete(ids: List<String>): PayeesResult<Int> = call { api ->
        if (ids.size == 1) {
            val response = api.delete(ids.single())
            if (!response.isSuccessful) throw HttpException(response)
            1
        } else {
            api.bulkDelete(BulkDeleteDto(ids)).deleted
        }
    }

    suspend fun merge(targetId: String, sourceIds: List<String>): PayeesResult<MergeResultDto> =
        call { it.merge(MergeDto(targetId, sourceIds)) }

    suspend fun summary(id: String): PayeesResult<PayeeSummaryDto> = call { it.summary(id) }

    suspend fun transactions(id: String, limit: Int): PayeesResult<List<PayeeTransactionDto>> =
        call { it.transactions(id, limit).items }

    private suspend fun <T> call(block: suspend (PayeesApi) -> T): PayeesResult<T> =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext PayeesResult.Failure(PayeesError.OFFLINE)
            val api =
                clientFactory.retrofit(config, authenticated = true).create(PayeesApi::class.java)
            try {
                PayeesResult.Success(block(api))
            } catch (exception: HttpException) {
                exception.toFailure()
            } catch (_: SerializationException) {
                PayeesResult.Failure(PayeesError.SERVER_ERROR)
            } catch (exception: IOException) {
                PayeesResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> PayeesError.UNTRUSTED_CERTIFICATE
                        else -> PayeesError.OFFLINE
                    },
                )
            }
        }

    /** Securo answers a payee with invoices with `{"detail": {"code": "payee_has_invoices", "message": …}}`. */
    private fun HttpException.toFailure(): PayeesResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()?.let {
                json.decodeFromString(
                    ErrorDto.serializer(),
                    it
                ).detail.sanitizedServerText()
            }
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val text = (detail as? JsonPrimitive)?.contentOrNull
        val code =
            runCatching { detail?.jsonObject?.get("code")?.jsonPrimitive?.contentOrNull }.getOrNull()
        val message = text
            ?: runCatching { detail?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull }.getOrNull()
        val error = when {
            code == "payee_has_invoices" -> PayeesError.HAS_INVOICES
            text == DUPLICATE_NAME_DETAIL || code == DUPLICATE_NAME_DETAIL -> PayeesError.DUPLICATE_NAME
            code() == HttpStatus.FORBIDDEN -> if (text == READ_ONLY_ROLE_DETAIL) PayeesError.READ_ONLY else PayeesError.REJECTED
            code() == HttpStatus.NOT_FOUND -> PayeesError.NOT_FOUND
            code() == HttpStatus.CONFLICT -> PayeesError.HAS_INVOICES
            code() in listOf(
                HttpStatus.BAD_REQUEST,
                HttpStatus.UNPROCESSABLE_ENTITY
            ) -> PayeesError.REJECTED

            code() == HttpStatus.UNAUTHORIZED -> PayeesError.OFFLINE
            else -> PayeesError.SERVER_ERROR
        }
        // A known code has the app's own words; Securo's is a code, not a sentence.
        return PayeesResult.Failure(
            error,
            message.takeUnless { error == PayeesError.DUPLICATE_NAME })
    }
}

/** Securo's `detail` when another payee already has the name. */
private const val DUPLICATE_NAME_DETAIL = "duplicate_payee_name"
