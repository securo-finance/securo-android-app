package com.usesecuro.feature.budgets.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/budgets.py`. Months are the first day, `YYYY-MM-01`. */
internal interface BudgetsApi {
    /** Without a month: every budget row of the workspace, recurring history included. */
    @GET("api/budgets")
    suspend fun list(): List<BudgetDto>

    @POST("api/budgets")
    suspend fun create(@Body body: BudgetCreateDto): BudgetDto

    @PATCH("api/budgets/{id}")
    suspend fun update(@Path("id") id: String, @Body body: BudgetUpdateDto): BudgetDto

    @DELETE("api/budgets/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    /** Spending per category for the month, with the budget in effect (`BudgetVsActual`). */
    @GET("api/budgets/comparison")
    suspend fun comparison(@Query("month") month: String): List<BudgetComparisonDto>

    @GET("api/budgets/suggestions")
    suspend fun suggestions(
        @Query("month") month: String,
        @Query("months") months: Int
    ): BudgetSuggestionsDto

    @POST("api/budgets/copy-month")
    suspend fun copyMonth(@Body body: CopyMonthDto): List<BudgetDto>

    @GET("api/budgets/rollover-summary")
    suspend fun rollover(@Query("month") month: String): RolloverSummaryDto

    @GET("api/budgets/forecast")
    suspend fun forecast(
        @Query("start_month") startMonth: String,
        @Query("months") months: Int
    ): ForecastDto
}

@Serializable
data class BudgetSuggestionsDto(val suggestions: List<BudgetSuggestionDto> = emptyList())

@Serializable
data class BudgetSuggestionDto(
    @SerialName("category_id") val categoryId: String,
    @SerialName("category_name") val categoryName: String,
    @SerialName("category_icon") val categoryIcon: String? = null,
    @SerialName("category_color") val categoryColor: String,
    @SerialName("suggested_amount") @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    @SerialName("existing_budget") val existingBudget: Boolean = false,
)

@Serializable
data class CopyMonthDto(
    @SerialName("source_month") val sourceMonth: String,
    @SerialName("target_month") val targetMonth: String,
    @SerialName("adjustment_percentage") @Serializable(with = BigDecimalSerializer::class) val adjustment: BigDecimal,
    @SerialName("overwrite_existing") val overwrite: Boolean,
)

@Serializable
data class RolloverSummaryDto(
    val month: String,
    @SerialName("total_budgeted") @Serializable(with = BigDecimalSerializer::class) val budgeted: BigDecimal,
    @SerialName("total_spent") @Serializable(with = BigDecimalSerializer::class) val spent: BigDecimal,
    @SerialName("total_projected_spent") @Serializable(with = BigDecimalSerializer::class) val projected: BigDecimal,
    @SerialName("net_surplus") @Serializable(with = BigDecimalSerializer::class) val surplus: BigDecimal,
    val categories: List<RolloverCategoryDto> = emptyList(),
)

@Serializable
data class RolloverCategoryDto(
    @SerialName("category_name") val categoryName: String,
    @Serializable(with = BigDecimalSerializer::class) val budgeted: BigDecimal,
    @SerialName("projected_spent") @Serializable(with = BigDecimalSerializer::class) val projected: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val remaining: BigDecimal,
)

@Serializable
data class ForecastDto(val items: List<ForecastItemDto> = emptyList())

@Serializable
data class ForecastItemDto(
    val month: String,
    @SerialName("projected_budget") @Serializable(with = BigDecimalSerializer::class) val budget: BigDecimal,
    @SerialName("projected_spend") @Serializable(with = BigDecimalSerializer::class) val spend: BigDecimal,
    @SerialName("projected_variance") @Serializable(with = BigDecimalSerializer::class) val variance: BigDecimal,
)

@Serializable
data class BudgetDto(
    val id: String,
    @SerialName("category_id") val categoryId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val month: String,
    @SerialName("is_recurring") val isRecurring: Boolean = false,
)

@Serializable
data class BudgetCreateDto(
    @SerialName("category_id") val categoryId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val month: String,
    @SerialName("is_recurring") val isRecurring: Boolean,
)

@Serializable
data class BudgetUpdateDto(
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
)

@Serializable
data class BudgetComparisonDto(
    @SerialName("category_id") val categoryId: String,
    @SerialName("category_name") val categoryName: String,
    @SerialName("category_icon") val categoryIcon: String = "circle-help",
    @SerialName("category_color") val categoryColor: String = "#6B7280",
    @SerialName("group_name") val groupName: String? = null,
    @SerialName("actual_amount") @Serializable(with = BigDecimalSerializer::class)
    val actualAmount: BigDecimal = BigDecimal.ZERO,
    /** Posted + pending + future + recurring projections; `null` from servers before it existed. */
    @SerialName("projected_amount") @Serializable(with = BigDecimalSerializer::class)
    val projectedAmount: BigDecimal? = null,
    @SerialName("prev_month_amount") @Serializable(with = BigDecimalSerializer::class)
    val previousMonthAmount: BigDecimal = BigDecimal.ZERO,
)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
