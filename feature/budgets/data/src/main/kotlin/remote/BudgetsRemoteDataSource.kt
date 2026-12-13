package com.usesecuro.feature.budgets.data.remote

import com.usesecuro.core.model.Money
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.MissingRouteException
import com.usesecuro.core.network.newerRoute
import com.usesecuro.core.network.ISO_MONTH_LENGTH
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.budgets.data.local.BudgetEntity
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/budgets` with the session token. Every call maps failures to [BudgetsError]. */
class BudgetsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetchAll(): BudgetsResult<List<BudgetEntity>> =
        call { api -> api.list().map { it.toEntity() } }

    suspend fun create(local: BudgetEntity): BudgetsResult<BudgetEntity> =
        call { api ->
            api.create(
                BudgetCreateDto(
                    local.categoryId,
                    local.amount,
                    local.month,
                    local.isRecurring
                )
            ).toEntity()
        }

    suspend fun update(local: BudgetEntity): BudgetsResult<BudgetEntity> =
        call { api -> api.update(local.id, BudgetUpdateDto(local.amount)).toEntity() }

    suspend fun delete(id: String): BudgetsResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    /** The month's spending, re-encoded for the cache. */
    suspend fun comparison(month: String): BudgetsResult<List<BudgetComparisonDto>> =
        call { api -> api.comparison(month) }

    suspend fun suggestions(month: String, months: Int): BudgetsResult<List<BudgetSuggestionDto>> =
        call { api -> newerRoute { api.suggestions(month, months).suggestions } }

    suspend fun copyMonth(body: CopyMonthDto): BudgetsResult<Int> =
        call { api -> newerRoute { api.copyMonth(body).size } }

    suspend fun rollover(month: String): BudgetsResult<RolloverSummaryDto> =
        call { api -> newerRoute { api.rollover(month) } }

    suspend fun forecast(month: String, months: Int): BudgetsResult<ForecastDto> =
        call { api -> newerRoute { api.forecast(month, months) } }

    private suspend fun <T> call(block: suspend (BudgetsApi) -> T): BudgetsResult<T> =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext BudgetsResult.Failure(BudgetsError.OFFLINE)
            val api =
                clientFactory.retrofit(config, authenticated = true).create(BudgetsApi::class.java)
            try {
                BudgetsResult.Success(block(api))
            } catch (exception: HttpException) {
                exception.toFailure()
            } catch (_: MissingRouteException) {
                BudgetsResult.Failure(BudgetsError.UNSUPPORTED)
            } catch (_: SerializationException) {
                BudgetsResult.Failure(BudgetsError.SERVER_ERROR)
            } catch (exception: IOException) {
                BudgetsResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> BudgetsError.UNTRUSTED_CERTIFICATE
                        else -> BudgetsError.OFFLINE
                    },
                )
            }
        }

    /** Maps Securo's answers (`budgets.py`, `workspace_context.require_write`). */
    private fun HttpException.toFailure(): BudgetsResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()
                ?.let {
                    json.decodeFromString(
                        ErrorDto.serializer(),
                        it
                    ).detail.sanitizedServerText() as? JsonPrimitive
                }
                ?.contentOrNull
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) BudgetsError.READ_ONLY else BudgetsError.REJECTED
            HttpStatus.NOT_FOUND -> BudgetsError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> BudgetsError.REJECTED
            // 401 already ended the session through the auth interceptor.
            HttpStatus.UNAUTHORIZED -> BudgetsError.OFFLINE
            else -> BudgetsError.SERVER_ERROR
        }
        return BudgetsResult.Failure(error, detail)
    }
}

private fun BudgetDto.toEntity() = BudgetEntity(
    id = id,
    categoryId = categoryId,
    amount = amount.setScale(Money.SCALE, java.math.RoundingMode.HALF_EVEN),
    // The server stores the first day; normalize anyway so text order is month order.
    month = month.take(ISO_MONTH_LENGTH) + "-01",
    isRecurring = isRecurring,
    syncState = SyncState.SYNCED,
)
