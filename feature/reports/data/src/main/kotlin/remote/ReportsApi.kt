package com.usesecuro.feature.reports.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import java.math.BigDecimal

/**
 * `backend/app/api/reports.py`: `/net-worth`, `/income-expenses` and `/cash-flow` share one response.
 * Lists repeat their key (`account_ids=a&account_ids=b`), as FastAPI reads them.
 */
internal interface ReportsApi {
    @GET("api/reports/{type}")
    suspend fun report(
        @Path("type") type: String,
        @QueryMap query: Map<String, String>,
        @Query("account_ids") accountIds: List<String>,
        @Query("asset_group_ids") walletIds: List<String>,
    ): ReportDto

    /** `backend/app/api/collections.py`. */
    /** Securo 0.21: the plugins installed in the workspace, with the reports they add (404 while plugins are off). */
    @GET("api/plugins")
    suspend fun installedPlugins(): List<InstalledPluginDto>

    @GET("api/reports/plugins/{owner}/{name}/{key}")
    suspend fun pluginReport(
        @Path("owner") owner: String,
        @Path("name") name: String,
        @Path("key") key: String,
        @Query("start_date") start: String,
        @Query("end_date") end: String,
        @Query("account_ids") accountIds: List<String>?,
    ): PluginReportDto

    @GET("api/collections")
    suspend fun collections(): List<CollectionDto>

    @GET("api/reports/category-statement")
    suspend fun categoryStatement(
        @Query("month") month: String,
        @Query("months") months: Int
    ): CategoryStatementDto
}

/** `CategoryStatementResponse` (Securo 0.19). */
@Serializable
data class CategoryStatementDto(
    val currency: String,
    val months: List<String>,
    val income: StatementSectionDto,
    val expenses: StatementSectionDto,
)

@Serializable
data class StatementSectionDto(
    val totals: List<@Serializable(with = BigDecimalSerializer::class) BigDecimal> = emptyList(),
    val rows: List<StatementRowDto> = emptyList(),
)

@Serializable
data class StatementRowDto(
    val key: String,
    val label: String? = null,
    val color: String? = null,
    val icon: String? = null,
    val values: List<@Serializable(with = BigDecimalSerializer::class) BigDecimal> = emptyList(),
    val children: List<StatementRowDto> = emptyList(),
)

@Serializable
data class CollectionDto(
    val id: String,
    val name: String,
    val color: String = "#6366F1",
    @SerialName("account_ids") val accountIds: List<String> = emptyList(),
    @SerialName("wallet_ids") val walletIds: List<String> = emptyList(),
)

@Serializable
data class ReportDto(
    val summary: SummaryDto,
    val trend: List<PointDto> = emptyList(),
    val meta: MetaDto,
    val composition: List<ItemDto> = emptyList(),
    /** Income vs expenses only: the top categories per group, each with one value per period. */
    @SerialName("category_trend") val categoryTrend: List<CategoryTrendDto>? = null,
)

@Serializable
data class CategoryTrendDto(
    val key: String,
    val label: String,
    val color: String = "#6B7280",
    @Serializable(with = BigDecimalSerializer::class) val total: BigDecimal = BigDecimal.ZERO,
    val group: String? = null,
    val series: List<PointDto> = emptyList(),
)

@Serializable
data class SummaryDto(
    @SerialName("primary_value") @Serializable(with = BigDecimalSerializer::class) val primaryValue: BigDecimal,
    @SerialName("change_amount") @Serializable(with = BigDecimalSerializer::class) val changeAmount: BigDecimal = BigDecimal.ZERO,
    @SerialName("change_percent") val changePercent: Double? = null,
    val breakdowns: List<ItemDto> = emptyList(),
)

@Serializable
data class PointDto(
    val date: String,
    @Serializable(with = BigDecimalSerializer::class) val value: BigDecimal,
    val breakdowns: Map<String, @Serializable(with = BigDecimalSerializer::class) BigDecimal> = emptyMap(),
)

@Serializable
data class ItemDto(
    val key: String,
    val label: String,
    @Serializable(with = BigDecimalSerializer::class) val value: BigDecimal,
    val color: String = "#6B7280",
    val group: String? = null,
)

@Serializable
data class MetaDto(
    val currency: String = "USD",
    @SerialName("forecast_start_date") val forecastStartDate: String? = null,
    /** Cash flow (Securo 0.16.4+): the first day the projected balance goes below zero, if it does. */
    @SerialName("runway_date") val runwayDate: String? = null,
    /** Cash flow (Securo 0.16.4+): the lowest projected balance from today on, and its day. */
    @SerialName("lowest_balance") @Serializable(with = BigDecimalSerializer::class) val lowestBalance: BigDecimal? = null,
    @SerialName("lowest_balance_date") val lowestBalanceDate: String? = null,
)
