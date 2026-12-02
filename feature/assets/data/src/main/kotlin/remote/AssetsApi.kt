package com.usesecuro.feature.assets.data.remote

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
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/assets.py` and `asset_groups.py`. */
internal interface AssetsApi {
    @GET("api/assets")
    suspend fun list(@Query("include_archived") includeArchived: Boolean = true): List<AssetDto>

    @POST("api/assets")
    suspend fun create(@Body body: JsonObject): AssetDto

    /** Partial; `null` clears optional fields and ungroups. [regenerateGrowth] rewrites rule values. */
    @PATCH("api/assets/{id}")
    suspend fun update(
        @Path("id") id: String,
        @Body body: JsonObject,
        @Query("regenerate_growth") regenerateGrowth: Boolean
    ): AssetDto

    @DELETE("api/assets/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("api/assets/{id}/refresh-price")
    suspend fun refreshPrice(@Path("id") id: String): AssetDto

    /** Securo 0.21: re-quote every market-priced holding of the workspace at once. */
    @POST("api/assets/refresh-prices")
    suspend fun refreshAllPrices(): AssetPriceRefreshResultDto

    @GET("api/assets/{id}/values")
    suspend fun values(@Path("id") id: String): List<AssetValueDto>

    @POST("api/assets/{id}/values")
    suspend fun addValue(@Path("id") id: String, @Body body: AssetValueCreateDto): AssetValueDto

    @DELETE("api/assets/values/{id}")
    suspend fun deleteValue(@Path("id") id: String): Response<Unit>

    @GET("api/assets/market/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("limit") limit: Int = 15
    ): List<MarketSymbolDto>

    @GET("api/assets/market/quote")
    suspend fun quote(@Query("symbol") symbol: String): MarketQuoteDto

    @GET("api/assets/{id}/value-trend")
    suspend fun valueTrend(
        @Path("id") id: String,
        @Query("months") months: Int = 120
    ): List<TrendPointDto>

    @GET("api/assets/{id}/transactions")
    suspend fun trades(@Path("id") id: String): List<AssetTradeDto>

    @GET("api/assets/transactions")
    suspend fun allTrades(
        @Query("kind") kind: String?,
        @Query("limit") limit: Int = 2000
    ): List<AssetTradeDto>

    @POST("api/assets/{id}/transactions")
    suspend fun addTrade(@Path("id") id: String, @Body body: TradeWriteDto): AssetDto

    @PATCH("api/assets/transactions/{id}")
    suspend fun updateTrade(@Path("id") id: String, @Body body: TradeWriteDto): AssetDto

    @DELETE("api/assets/transactions/{id}")
    suspend fun deleteTrade(@Path("id") id: String): AssetDto

    @POST("api/assets/buy")
    suspend fun buy(@Body body: BuyDto): AssetDto

    @GET("api/assets/portfolio-trend")
    suspend fun portfolioTrend(): JsonObject

    @retrofit2.http.Multipart
    @POST("api/assets/import/preview")
    suspend fun importPreview(
        @retrofit2.http.Part file: okhttp3.MultipartBody.Part,
        @retrofit2.http.Part("column_mapping") columnMapping: okhttp3.RequestBody?,
        @retrofit2.http.Part("date_format") dateFormat: okhttp3.RequestBody?,
        @retrofit2.http.Part("group_id") groupId: okhttp3.RequestBody?,
    ): ImportPreviewDto

    @POST("api/assets/import")
    suspend fun importOrders(@Body body: ImportRequestDto): ImportResultDto

    @GET("api/assets/import/template")
    suspend fun importTemplate(): okhttp3.ResponseBody

    /** Every import of the workspace (statements and broker orders); `import_logs.py`. */
    @GET("api/import-logs")
    suspend fun importLogs(): List<ImportLogDto>

    /** Undoes an import: for broker orders Securo removes them and recomputes the holdings. */
    @DELETE("api/import-logs/{id}")
    suspend fun deleteImportLog(@Path("id") id: String): Response<Unit>

    @GET("api/asset-groups")
    suspend fun groups(): List<AssetGroupDto>

    /** Securo 0.23: `provider` and `benchmark` pair up, one per comparison (five at most). */
    @GET("api/assets/performance")
    suspend fun performance(
        @Query("period") period: String,
        @Query("provider") providers: List<String>,
        @Query("benchmark") symbols: List<String>,
        /** Securo 0.24: `twr` or `mwr`; older servers ignore it. */
        @Query("method") method: String?,
    ): PerformanceDto

    /** Securo 0.24: net money put in, as of each day it changed. */
    @GET("api/assets/portfolio-invested")
    suspend fun portfolioInvested(): List<InvestedPointDto>

    /** Securo 0.24: how many holdings are archived, by wallet. */
    @GET("api/assets/archived-count")
    suspend fun archivedCount(): ArchivedCountDto

    /** Securo 0.24: one wallet's holdings (or the ungrouped ones) in this order. */
    @PUT("api/assets/order")
    suspend fun orderAssets(@Body body: AssetOrderDto): Response<Unit>

    @GET("api/assets/benchmarks/search")
    suspend fun searchBenchmarks(@Query("q") query: String): List<BenchmarkMatchDto>

    @POST("api/asset-groups")
    suspend fun createGroup(@Body body: AssetGroupWriteDto): AssetGroupDto

    @PATCH("api/asset-groups/{id}")
    suspend fun updateGroup(@Path("id") id: String, @Body body: AssetGroupWriteDto): AssetGroupDto

    @DELETE("api/asset-groups/{id}")
    suspend fun deleteGroup(@Path("id") id: String): Response<Unit>

    /** Securo 0.23: the wallets in this order; the ones left out keep their places. */
    @PUT("api/asset-groups/order")
    suspend fun orderGroups(@Body body: AssetGroupOrderDto): Response<Unit>
}

@Serializable
data class AssetGroupOrderDto(@SerialName("group_ids") val groupIds: List<String>)

@Serializable
data class AssetOrderDto(@SerialName("asset_ids") val assetIds: List<String>)

@Serializable
internal data class InvestedPointDto(val date: String, @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal)

@Serializable
internal data class ArchivedCountDto(
    val count: Int = 0,
    @SerialName("by_wallet") val byWallet: Map<String, Int> = emptyMap(),
    val ungrouped: Int = 0,
)

/** Securo 0.21's `AssetPriceRefreshResult`: how the bulk re-quote went. */
@Serializable
data class AssetPriceRefreshResultDto(
    val refreshed: Int = 0,
    val skipped: Int = 0,
    @SerialName("rate_limited") val rateLimited: Int = 0,
)

@Serializable
data class AssetDto(
    val id: String,
    val name: String,
    val type: String = "other",
    val currency: String = "USD",
    @Serializable(with = BigDecimalSerializer::class) val units: BigDecimal? = null,
    @SerialName("valuation_method") val valuationMethod: String = "manual",
    @SerialName("purchase_date") val purchaseDate: String? = null,
    @SerialName("purchase_price") @Serializable(with = BigDecimalSerializer::class) val purchasePrice: BigDecimal? = null,
    @SerialName("sell_date") val sellDate: String? = null,
    @SerialName("sell_price") @Serializable(with = BigDecimalSerializer::class) val sellPrice: BigDecimal? = null,
    @SerialName("growth_type") val growthType: String? = null,
    @SerialName("growth_rate") @Serializable(with = BigDecimalSerializer::class) val growthRate: BigDecimal? = null,
    @SerialName("growth_frequency") val growthFrequency: String? = null,
    @SerialName("growth_start_date") val growthStartDate: String? = null,
    @SerialName("is_archived") val isArchived: Boolean = false,
    val position: Int = 0,
    @SerialName("current_value") @Serializable(with = BigDecimalSerializer::class) val currentValue: BigDecimal? = null,
    @SerialName("current_value_primary") @Serializable(with = BigDecimalSerializer::class) val currentValuePrimary: BigDecimal? = null,
    @SerialName("gain_loss") @Serializable(with = BigDecimalSerializer::class) val gainLoss: BigDecimal? = null,
    val source: String = "manual",
    @SerialName("connection_id") val connectionId: String? = null,
    @SerialName("group_id") val groupId: String? = null,
    val ticker: String? = null,
    @SerialName("last_price") @Serializable(with = BigDecimalSerializer::class) val lastPrice: BigDecimal? = null,
    @SerialName("transaction_count") val transactionCount: Int = 0,
    @SerialName("ticker_exchange") val tickerExchange: String? = null,
    @SerialName("last_price_at") val lastPriceAt: String? = null,
    /** Securo 0.22: the date a sync provider's value refers to; an old one flags a position it stopped updating. */
    @SerialName("provider_value_date") val providerValueDate: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("average_price") @Serializable(with = BigDecimalSerializer::class) val averagePrice: BigDecimal? = null,
    @SerialName("total_invested") @Serializable(with = BigDecimalSerializer::class) val totalInvested: BigDecimal? = null,
    @SerialName("realized_gain") @Serializable(with = BigDecimalSerializer::class) val realizedGain: BigDecimal? = null,
)

@Serializable
data class AssetValueDto(
    val id: String,
    @SerialName("asset_id") val assetId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val date: String,
    val source: String = "manual",
)

@Serializable
data class AssetValueCreateDto(
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val date: String,
)

@Serializable
data class AssetGroupDto(
    val id: String,
    val name: String,
    val icon: String = "wallet",
    val color: String = "#0EA5E9",
    val position: Int = 0,
    val source: String = "manual",
    @SerialName("institution_name") val institutionName: String? = null,
)

@Serializable
data class AssetGroupWriteDto(val name: String, val icon: String, val color: String)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)

@Serializable
data class MarketSymbolDto(
    val symbol: String,
    val name: String? = null,
    val exchange: String? = null,
    @SerialName("quote_type") val quoteType: String? = null,
)

@Serializable
data class MarketQuoteDto(
    val symbol: String,
    val name: String? = null,
    val exchange: String? = null,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val price: BigDecimal,
    @SerialName("quote_type") val quoteType: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
)

@Serializable
data class TrendPointDto(
    val date: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal
)

@Serializable
data class AssetTradeDto(
    val id: String,
    @SerialName("asset_id") val assetId: String,
    val kind: String,
    @Serializable(with = BigDecimalSerializer::class) val quantity: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val price: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val fee: BigDecimal = BigDecimal.ZERO,
    val date: String,
    val source: String = "manual",
    val notes: String? = null,
    @SerialName("asset_name") val assetName: String? = null,
    val ticker: String? = null,
    val currency: String? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("old_units") val oldUnits: Int? = null,
    @SerialName("new_units") val newUnits: Int? = null,
)

@Serializable
data class TradeWriteDto(
    val kind: String,
    /** `null` on a split, which changes units instead. */
    @Serializable(with = BigDecimalSerializer::class) val quantity: BigDecimal?,
    @Serializable(with = BigDecimalSerializer::class) val price: BigDecimal?,
    @Serializable(with = BigDecimalSerializer::class) val fee: BigDecimal,
    val date: String,
    val notes: String? = null,
    /** A split's units before and after (a 4-for-1 split is 1 → 4); `null` on buys and sells. */
    @SerialName("old_units") val oldUnits: Int? = null,
    @SerialName("new_units") val newUnits: Int? = null,
)

@Serializable
data class BuyDto(
    val ticker: String,
    @Serializable(with = BigDecimalSerializer::class) val quantity: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val price: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val fee: BigDecimal,
    val date: String,
    val name: String? = null,
    @SerialName("group_id") val groupId: String? = null,
    val notes: String? = null,
)

@Serializable
data class ImportOrderDto(
    val row: Int,
    val ticker: String,
    val date: String,
    val kind: String = "buy",
    @Serializable(with = BigDecimalSerializer::class) val quantity: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val price: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val fee: BigDecimal = BigDecimal.ZERO,
    val currency: String? = null,
    val name: String? = null,
    val notes: String? = null,
    @SerialName("external_id") val externalId: String? = null,
)

@Serializable
data class ImportRowErrorDto(
    val row: Int,
    val reason: String,
    val ticker: String? = null,
    val detail: String? = null
)

@Serializable
data class ImportWarningDto(val ticker: String, val reason: String, val wallet: String? = null)

@Serializable
data class ImportPreviewDto(
    val orders: List<ImportOrderDto> = emptyList(),
    val errors: List<ImportRowErrorDto> = emptyList(),
    val warnings: List<ImportWarningDto> = emptyList(),
    @SerialName("csv_columns") val csvColumns: List<String> = emptyList(),
    @SerialName("parse_error") val parseError: String? = null,
    @SerialName("holdings_created") val holdingsCreated: Int = 0,
    @SerialName("holdings_matched") val holdingsMatched: Int = 0,
    val skipped: Int = 0,
)

@Serializable
data class ImportRequestDto(
    val orders: List<ImportOrderDto>,
    @SerialName("group_id") val groupId: String? = null,
    val filename: String? = null,
)

@Serializable
data class ImportResultDto(
    val imported: Int = 0,
    val skipped: Int = 0,
    @SerialName("holdings_created") val holdingsCreated: Int = 0,
    @SerialName("holdings_matched") val holdingsMatched: Int = 0,
    val errors: List<ImportRowErrorDto> = emptyList(),
    @SerialName("import_log_id") val importLogId: String? = null,
)

/** One entry of `/api/import-logs` (`ImportLogRead`); only the fields an order import fills. */
@Serializable
data class ImportLogDto(
    val id: String,
    val entity: String = "",
    val filename: String = "",
    val format: String = "",
    @SerialName("transaction_count") val transactionCount: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
)
