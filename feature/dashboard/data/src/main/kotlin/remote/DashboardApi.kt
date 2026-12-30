package com.usesecuro.feature.dashboard.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/dashboard.py`. `month` is the first day of the month, `YYYY-MM-01`. */
internal interface DashboardApi {
    @GET("api/dashboard/summary")
    suspend fun summary(@Query("month") month: String): SummaryDto

    @GET("api/dashboard/spending-by-category")
    suspend fun spendingByCategory(@Query("month") month: String): List<CategorySpendingDto>

    /** The last [months] months up to the current one. */
    @GET("api/dashboard/monthly-trend")
    suspend fun monthlyTrend(@Query("months") months: Int = TREND_MONTHS): List<MonthlyTrendDto>

    @GET("api/dashboard/balance-history")
    suspend fun balanceHistory(@Query("month") month: String): BalanceHistoryDto

    @GET("api/dashboard/projected-transactions")
    suspend fun projectedTransactions(@Query("month") month: String): List<ProjectedTransactionDto>

    companion object {
        const val TREND_MONTHS = 6
    }
}

/** Everything the dashboard shows for one month; also the format saved on the device. */
@Serializable
data class DashboardBundleDto(
    val month: String,
    val summary: SummaryDto,
    val spending: List<CategorySpendingDto>,
    val trend: List<MonthlyTrendDto>,
    val balanceHistory: BalanceHistoryDto,
    val upcoming: List<ProjectedTransactionDto>,
)

@Serializable
data class SummaryDto(
    @SerialName("total_balance_primary") @Serializable(with = BigDecimalSerializer::class)
    val totalBalancePrimary: BigDecimal = BigDecimal.ZERO,
    @SerialName("projected_balance_primary") @Serializable(with = BigDecimalSerializer::class)
    val projectedBalancePrimary: BigDecimal = BigDecimal.ZERO,
    @SerialName("assets_value_primary") @Serializable(with = BigDecimalSerializer::class)
    val assetsValuePrimary: BigDecimal = BigDecimal.ZERO,
    /** Securo 0.21: liquid cash (checking + savings + wallet), in the primary currency. */
    @SerialName("cash_balance_primary") @Serializable(with = BigDecimalSerializer::class)
    val cashBalancePrimary: BigDecimal = BigDecimal.ZERO,
    /** Securo 0.21: investment-account balances (type=investment), in the primary currency. */
    @SerialName("investment_accounts_primary") @Serializable(with = BigDecimalSerializer::class)
    val investmentAccountsPrimary: BigDecimal = BigDecimal.ZERO,
    @SerialName("monthly_income_primary") @Serializable(with = BigDecimalSerializer::class)
    val monthlyIncomePrimary: BigDecimal = BigDecimal.ZERO,
    @SerialName("monthly_expenses_primary") @Serializable(with = BigDecimalSerializer::class)
    val monthlyExpensesPrimary: BigDecimal = BigDecimal.ZERO,
    @SerialName("projected_income_primary") @Serializable(with = BigDecimalSerializer::class)
    val projectedIncomePrimary: BigDecimal = BigDecimal.ZERO,
    @SerialName("projected_expenses_primary") @Serializable(with = BigDecimalSerializer::class)
    val projectedExpensesPrimary: BigDecimal = BigDecimal.ZERO,
    @SerialName("balance_date") val balanceDate: String,
    @SerialName("accounts_count") val accountsCount: Int = 0,
    @SerialName("pending_categorization") val pendingCategorization: Int = 0,
    @SerialName("pending_categorization_amount") @Serializable(with = BigDecimalSerializer::class)
    val pendingCategorizationAmount: BigDecimal = BigDecimal.ZERO,
    @SerialName("primary_currency") val primaryCurrency: String = "USD",
    /** Money in accounts per currency, each in its own currency (currency code → amount). */
    @SerialName("total_balance")
    val totalBalance: Map<String, @Serializable(with = BigDecimalSerializer::class) BigDecimal> = emptyMap(),
    /** What group splits leave pending, in the primary currency: positive is owed to the user. */
    @SerialName("pending_shares_net") @Serializable(with = BigDecimalSerializer::class)
    val pendingSharesNet: BigDecimal = BigDecimal.ZERO,
)

@Serializable
data class CategorySpendingDto(
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("category_name") val categoryName: String,
    @SerialName("category_color") val categoryColor: String = "#6B7280",
    /** Settled transactions only. */
    @Serializable(with = BigDecimalSerializer::class) val total: BigDecimal,
    /**
     * Settled plus pending and future transactions and recurring projections: the amount the web
     * shows. Servers before Securo 0.22 don't send it; [total] stands in.
     */
    @SerialName("projected_total") @Serializable(with = BigDecimalSerializer::class)
    val projectedTotal: BigDecimal? = null,
    /** The share of [total]; the app recomputes it from the amount it shows. */
    val percentage: Double = 0.0,
)

@Serializable
data class MonthlyTrendDto(
    /** `YYYY-MM`. */
    val month: String,
    @Serializable(with = BigDecimalSerializer::class) val income: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val expenses: BigDecimal,
)

/**
 * Securo's `BalanceHistory` (0.17+). [current] is the balance; [baseline] is already change since
 * the month opened. With exactly one comparison month the server sends [comparison] (a balance)
 * and [comparisonOpeningBalance] instead of a [baseline].
 */
@Serializable
data class BalanceHistoryDto(
    val current: List<DailyBalanceDto> = emptyList(),
    /** `null` in copies saved by app versions before this field was kept. */
    @SerialName("opening_balance") @Serializable(with = BigDecimalSerializer::class)
    val openingBalance: BigDecimal? = null,
    val baseline: List<DailyBaselineDto> = emptyList(),
    val comparison: List<DailyBalanceDto>? = null,
    @SerialName("comparison_opening_balance") @Serializable(with = BigDecimalSerializer::class)
    val comparisonOpeningBalance: BigDecimal? = null,
    /** `YYYY-MM`, only with a single comparison month. */
    @SerialName("comparison_month") val comparisonMonth: String? = null,
    /** `YYYY-MM` of every month compared to. */
    @SerialName("comparison_months") val comparisonMonths: List<String> = emptyList(),
    val netted: Boolean = false,
)

/** Median and quartiles of past months' change since their opening, on one day. */
@Serializable
data class DailyBaselineDto(
    val day: Int,
    @Serializable(with = BigDecimalSerializer::class) val median: BigDecimal? = null,
    @SerialName("lower_quartile") @Serializable(with = BigDecimalSerializer::class)
    val lowerQuartile: BigDecimal? = null,
    @SerialName("upper_quartile") @Serializable(with = BigDecimalSerializer::class)
    val upperQuartile: BigDecimal? = null,
)

@Serializable
data class DailyBalanceDto(
    val day: Int,
    @Serializable(with = BigDecimalSerializer::class) val balance: BigDecimal? = null,
)

@Serializable
data class ProjectedTransactionDto(
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    @SerialName("amount_primary") @Serializable(with = BigDecimalSerializer::class)
    val amountPrimary: BigDecimal? = null,
    val currency: String,
    val type: String,
    val date: String,
    @SerialName("category_name") val categoryName: String? = null,
    @SerialName("category_color") val categoryColor: String? = null,
)
