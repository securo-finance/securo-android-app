package com.usesecuro.feature.recurring.data.remote

import kotlinx.datetime.LocalDate
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.recurring.repositoryapi.PriceChange
import com.usesecuro.feature.recurring.repositoryapi.PriceHistoryStatus
import com.usesecuro.feature.recurring.repositoryapi.PriceHistory
import com.usesecuro.feature.recurring.repositoryapi.RecentPriceChange
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.recurring.data.local.RecurringEntity
import com.usesecuro.feature.recurring.data.local.RecurringMonthSummaryEntity
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

/** Talks to `/api/recurring-transactions` with the session token. */
class RecurringRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetchAll(): RecurringResult<List<RecurringEntity>> =
        call { api -> api.list().map { it.toEntity() } }

    suspend fun create(local: RecurringEntity): RecurringResult<RecurringEntity> = call { api ->
        api.create(
            RecurringCreateDto(
                description = local.description,
                amount = local.amount,
                currency = local.currency,
                type = local.type,
                frequency = local.frequency,
                weekendAdjustment = local.weekendAdjustment,
                dayOfMonth = local.dayOfMonth,
                startDate = local.startDate,
                endDate = local.endDate,
                accountId = local.accountId.orEmpty(),
                categoryId = local.categoryId,
                skipFirst = local.skipFirst,
                autoGenerate = local.autoGenerate,
            ),
        ).toEntity()
    }

    /** Sends every field, as the web does; `null`s clear the optional ones. */
    suspend fun update(local: RecurringEntity): RecurringResult<RecurringEntity> = call { api ->
        val body = buildJsonObject {
            put("description", JsonPrimitive(local.description))
            put("amount", JsonUnquotedLiteral(local.amount.toPlainString()))
            put("currency", JsonPrimitive(local.currency))
            put("type", JsonPrimitive(local.type))
            put("frequency", JsonPrimitive(local.frequency))
            put("weekend_adjustment", JsonPrimitive(local.weekendAdjustment))
            put("day_of_month", local.dayOfMonth?.let(::JsonPrimitive) ?: JsonNull)
            put("start_date", JsonPrimitive(local.startDate))
            put("end_date", local.endDate?.let(::JsonPrimitive) ?: JsonNull)
            local.accountId?.let { put("account_id", JsonPrimitive(it)) }
            put("category_id", local.categoryId?.let(::JsonPrimitive) ?: JsonNull)
            put("is_active", JsonPrimitive(local.isActive))
            put("auto_generate", JsonPrimitive(local.autoGenerate))
        }
        api.update(local.id, body).toEntity()
    }

    suspend fun delete(id: String): RecurringResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun generate(): RecurringResult<Int> = call { api -> api.generate().generated }

    suspend fun priceHistory(id: String): RecurringResult<PriceHistory> = call { api ->
        val dto = api.priceChanges(id)
        PriceHistory(
            status = when (dto.eligibility) {
                "changes_detected" -> PriceHistoryStatus.CHANGED
                "no_qualifying_change" -> PriceHistoryStatus.NO_CHANGE
                else -> PriceHistoryStatus.NOT_ENOUGH_CHARGES
            },
            changes = dto.changes.map { it.toPriceChange() },
        )
    }

    suspend fun recentPriceChanges(): RecurringResult<List<RecentPriceChange>> = call { api ->
        api.recentPriceChanges(RECENT_PRICE_CHANGES_LIMIT).mapNotNull { dto ->
            dto.recurringId?.let { RecentPriceChange(it, dto.toPriceChange()) }
        }
    }

    private fun PriceChangeDto.toPriceChange(): PriceChange {
        val code = CurrencyCode(currency)
        return PriceChange(
            previousDate = LocalDate.parse(previousDate.take(ISO_DATE_LENGTH)),
            currentDate = LocalDate.parse(currentDate.take(ISO_DATE_LENGTH)),
            previous = Money(previousAmount.setScale(Money.SCALE, RoundingMode.HALF_EVEN), code),
            current = Money(currentAmount.setScale(Money.SCALE, RoundingMode.HALF_EVEN), code),
            fraction = percentDelta.movePointLeft(2),
        )
    }

    /** [month] is the month's first day; the totals come in the user's primary currency. */
    suspend fun monthSummary(month: LocalDate): RecurringResult<RecurringMonthSummaryEntity> = call { api ->
        val dto = api.monthSummary(month.toString())
        RecurringMonthSummaryEntity(
            month = month.toString(),
            currency = dto.currency,
            income = dto.income.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            expenses = dto.expenses.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            net = dto.net.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            transferCount = dto.transferCount,
            unconvertedCount = dto.unconvertedCount,
        )
    }

    private suspend fun <T> call(block: suspend (RecurringApi) -> T): RecurringResult<T> =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext RecurringResult.Failure(RecurringError.OFFLINE)
            val api = clientFactory.retrofit(config, authenticated = true)
                .create(RecurringApi::class.java)
            try {
                RecurringResult.Success(block(api))
            } catch (exception: HttpException) {
                exception.toFailure()
            } catch (_: SerializationException) {
                RecurringResult.Failure(RecurringError.SERVER_ERROR)
            } catch (exception: IOException) {
                RecurringResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> RecurringError.UNTRUSTED_CERTIFICATE
                        else -> RecurringError.OFFLINE
                    },
                )
            }
        }

    private fun HttpException.toFailure(): RecurringResult.Failure {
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
            HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) RecurringError.READ_ONLY else RecurringError.REJECTED
            HttpStatus.NOT_FOUND -> RecurringError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> RecurringError.REJECTED
            HttpStatus.UNAUTHORIZED -> RecurringError.OFFLINE
            else -> RecurringError.SERVER_ERROR
        }
        return RecurringResult.Failure(error, detail)
    }
}

private fun RecurringDto.toEntity() = RecurringEntity(
    id = id,
    description = description,
    amount = amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    currency = currency,
    type = type,
    frequency = frequency,
    weekendAdjustment = weekendAdjustment,
    dayOfMonth = dayOfMonth,
    startDate = startDate.take(ISO_DATE_LENGTH),
    endDate = endDate?.take(ISO_DATE_LENGTH),
    accountId = accountId,
    categoryId = categoryId,
    isActive = isActive,
    autoGenerate = autoGenerate,
    nextOccurrence = nextOccurrence?.take(ISO_DATE_LENGTH),
    // A rate of exactly 1 is either a rule in the primary currency (whose converted amount is never
    // read) or a stale value: Securo doesn't convert again when an update moves a rule out of the
    // primary currency, and its FX jobs treat such a 1:1 as "not converted" too.
    amountPrimary = amountPrimary?.takeUnless { fxRateUsed?.compareTo(BigDecimal.ONE) == 0 }
        ?.abs()?.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    syncState = SyncState.SYNCED,
)

/** The most the server sends at once: one change per charge, and few people have more charges. */
private const val RECENT_PRICE_CHANGES_LIMIT = 50
