package com.usesecuro.feature.recurring.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/recurring_transactions.py`. */
internal interface RecurringApi {
    /** Every rule, inactive ones included; no paging. */
    @GET("api/recurring-transactions")
    suspend fun list(): List<RecurringDto>

    @POST("api/recurring-transactions")
    suspend fun create(@Body body: RecurringCreateDto): RecurringDto

    /** Partial; an explicit `null` clears `end_date`, `category_id` or `day_of_month`. */
    @PATCH("api/recurring-transactions/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): RecurringDto

    @DELETE("api/recurring-transactions/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    /** Creates every due transaction up to today, for all of the user's workspaces. */
    @POST("api/recurring-transactions/generate")
    suspend fun generate(): GenerateResultDto

    @GET("api/recurring-transactions/{id}/price-changes")
    suspend fun priceChanges(@Path("id") id: String): PriceHistoryDto

    /** Each rule's latest price change in the last 30 days, newest first (at most [limit], 1 to 50). */
    @GET("api/recurring-transactions/price-changes/recent")
    suspend fun recentPriceChanges(@Query("limit") limit: Int): List<PriceChangeDto>

    /** Income, expenses and net the rules expect in the month of [month] (`YYYY-MM-DD`), in the primary currency. */
    @GET("api/recurring-transactions/summary")
    suspend fun monthSummary(@Query("month") month: String): MonthSummaryDto
}

@Serializable
data class RecurringDto(
    val id: String,
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String = "USD",
    val type: String,
    val frequency: String,
    @SerialName("weekend_adjustment") val weekendAdjustment: String = "none",
    @SerialName("day_of_month") val dayOfMonth: Int? = null,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("auto_generate") val autoGenerate: Boolean = true,
    @SerialName("next_occurrence") val nextOccurrence: String? = null,
    @SerialName("amount_primary") @Serializable(with = BigDecimalSerializer::class)
    val amountPrimary: BigDecimal? = null,
    /** `1` for a rule in the primary currency, or for one still carrying a 1:1 stand-in. */
    @SerialName("fx_rate_used") @Serializable(with = BigDecimalSerializer::class)
    val fxRateUsed: BigDecimal? = null,
)

@Serializable
data class RecurringCreateDto(
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String,
    val type: String,
    val frequency: String,
    @SerialName("weekend_adjustment") val weekendAdjustment: String,
    @SerialName("day_of_month") val dayOfMonth: Int? = null,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("account_id") val accountId: String,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("skip_first") val skipFirst: Boolean,
    @SerialName("auto_generate") val autoGenerate: Boolean,
)

@Serializable
data class GenerateResultDto(val generated: Int = 0)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)

/** `RecurringPriceChangeHistoryRead` (Securo 0.20). */
@Serializable
data class PriceHistoryDto(
    val eligibility: String,
    val changes: List<PriceChangeDto> = emptyList(),
)

@Serializable
data class PriceChangeDto(
    /** Sent with every change; the recent list needs it to name the charge. */
    @SerialName("recurring_id") val recurringId: String? = null,
    @SerialName("previous_date") val previousDate: String,
    @SerialName("current_date") val currentDate: String,
    @SerialName("previous_amount") @Serializable(with = BigDecimalSerializer::class) val previousAmount: BigDecimal,
    @SerialName("current_amount") @Serializable(with = BigDecimalSerializer::class) val currentAmount: BigDecimal,
    val currency: String,
    /** A percentage (20 is 20%). */
    @SerialName("percent_delta") @Serializable(with = BigDecimalSerializer::class) val percentDelta: BigDecimal,
)

/** `RecurringMonthSummary`: each occurrence in the month, converted at the month's first-day rate. */
@Serializable
data class MonthSummaryDto(
    val month: String,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val income: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val expenses: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val net: BigDecimal,
    @SerialName("transfer_count") val transferCount: Int = 0,
    @SerialName("unconverted_count") val unconvertedCount: Int = 0,
)
