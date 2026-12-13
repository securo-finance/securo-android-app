package com.usesecuro.feature.assets.repositoryapi

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import java.math.BigDecimal
import java.math.RoundingMode

/** Securo's asset types, in the web's order. */
enum class AssetType(val wireName: String) {
    STOCK("stock"),
    ETF("etf"),
    CRYPTO("crypto"),
    FUND("fund"),
    REAL_ESTATE("real_estate"),
    VEHICLE("vehicle"),
    VALUABLE("valuable"),
    INVESTMENT("investment"),
    OTHER("other"),
    ;

    companion object {
        fun fromWire(value: String): AssetType =
            entries.firstOrNull { it.wireName == value } ?: OTHER
    }
}

/** How an asset is valued; it can't change after creation. */
enum class ValuationMethod(val wireName: String) {
    MANUAL("manual"),
    GROWTH_RULE("growth_rule"),
    MARKET_PRICE("market_price"),
    ;

    companion object {
        fun fromWire(value: String): ValuationMethod =
            entries.firstOrNull { it.wireName == value } ?: MANUAL
    }
}

enum class GrowthType(val wireName: String) {
    PERCENTAGE("percentage"),
    ABSOLUTE("absolute"),
    ;

    companion object {
        fun fromWire(value: String?): GrowthType? = entries.firstOrNull { it.wireName == value }
    }
}

enum class GrowthFrequency(val wireName: String) {
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    YEARLY("yearly"),
    ;

    companion object {
        fun fromWire(value: String?): GrowthFrequency? =
            entries.firstOrNull { it.wireName == value }
    }
}

/** Grows the value by [rate] (percent, or an amount) every [frequency], from [startDate]. */
data class GrowthRule(
    val type: GrowthType,
    val rate: BigDecimal,
    val frequency: GrowthFrequency,
    val startDate: LocalDate?,
)

/** A price per unit (a share, a coin): unlike [Money], it keeps every decimal the market quotes. */
data class UnitPrice(val amount: BigDecimal, val currency: CurrencyCode)

/** A holding (`AssetRead`). Securo computes the value of growth-rule and market-priced assets. */
/** A synced value older than this many days is treated as "not updating" (past weekends and holidays). */
private const val STALE_PROVIDER_DAYS = 7

data class Asset(
    val id: String,
    val name: String,
    val type: AssetType,
    val currency: CurrencyCode,
    val valuationMethod: ValuationMethod,
    /** Quantity held (market-priced holdings). */
    val units: BigDecimal?,
    /** The wallet (asset group), or `null` when ungrouped. */
    val groupId: String?,
    val currentValue: Money?,
    /** [currentValue] in the primary currency, as Securo converted it. */
    val currentValuePrimary: Money?,
    /** Current value minus purchase price. */
    val gainLoss: Money?,
    val purchaseDate: LocalDate?,
    val purchasePrice: Money?,
    val sellDate: LocalDate?,
    val sellPrice: Money?,
    val growth: GrowthRule?,
    val isArchived: Boolean,
    val ticker: String?,
    val lastPrice: UnitPrice?,
    /** When Securo last fetched [lastPrice]. */
    val lastPriceAtMillis: Long? = null,
    /** Securo 0.22: the date a sync provider's [currentValue] is from; an old one means it stopped updating. */
    val providerValueDate: LocalDate? = null,
    /** The provider's logo for [ticker], loaded from the provider like the web. */
    val logoUrl: String? = null,
    /** Weighted-average cost per unit of the units held (market-priced holdings). */
    val averagePrice: UnitPrice? = null,
    /** Cost basis of the units held. */
    val totalInvested: Money? = null,
    /** Gain or loss from sells so far. */
    val realizedGain: Money? = null,
    /**
     * [currentValuePrimary] before rounding to cents, for adding holdings up: totals round once,
     * like Securo and the web, so they don't drift a cent from theirs. `null` when unknown.
     */
    val currentValuePrimaryExact: BigDecimal? = null,
    /** Imported from a bank or broker connection: Securo keeps it up to date. */
    val isSynced: Boolean,
    /** Buys and sells recorded (market-priced holdings). */
    val transactionCount: Int,
    val syncState: SyncState,
    val syncError: String?,
) {
    val isSold: Boolean get() = sellDate != null

    /**
     * Securo 0.22: a synced holding whose provider stopped updating its value — its
     * [providerValueDate] is more than [STALE_PROVIDER_DAYS] old (past weekends and market
     * holidays), so the list flags it. [today] comes from the ViewModel's clock.
     */
    fun isPriceStale(today: LocalDate): Boolean =
        isSynced && !isSold && !isArchived && providerValueDate != null &&
            providerValueDate.daysUntil(today) > STALE_PROVIDER_DAYS

    /** Gain over the purchase price, e.g. 0.12 for +12%; `null` without a purchase price. */
    val gainFraction: Double?
        get() {
            val gain = gainLoss?.amount ?: return null
            val cost = purchasePrice?.amount?.takeIf { it.signum() > 0 } ?: return null
            return gain.divide(cost, 6, RoundingMode.HALF_EVEN).toDouble()
        }
}

/** A wallet (`AssetGroupRead`). */
data class AssetGroup(
    val id: String,
    val name: String,
    /** `#RRGGBB`. */
    val color: String,
    /** Imported from a connection; it can't be deleted. */
    val isSynced: Boolean,
    val institutionName: String?,
    val syncState: SyncState,
    val syncError: String?,
)

/** One point of an asset's value history (`AssetValueRead`). */
data class AssetValue(
    val id: String,
    val assetId: String,
    val amount: Money,
    val date: LocalDate,
    /** Written by the growth rule rather than by hand. */
    val isFromRule: Boolean,
    val syncState: SyncState,
)

/** What the asset form edits. Market-priced holdings only change name, type, wallet and archive. */
data class AssetDraft(
    val name: String,
    val type: AssetType,
    val currency: CurrencyCode,
    /** Manual or growth rule; ignored on edit (Securo can't change it). */
    val valuationMethod: ValuationMethod = ValuationMethod.MANUAL,
    val groupId: String? = null,
    val purchaseDate: LocalDate? = null,
    val purchasePrice: BigDecimal? = null,
    val sellDate: LocalDate? = null,
    val sellPrice: BigDecimal? = null,
    val growth: GrowthRule? = null,
    /** Create only, manual assets: the first value, dated today. */
    val currentValue: BigDecimal? = null,
    val isArchived: Boolean = false,
)

/** A ticker search result (`MarketSymbolMatch`). */
data class MarketSymbol(
    val symbol: String,
    val name: String?,
    val exchange: String?,
    val quoteType: String?
)

/** A live quote (`MarketSymbolQuote`), to preview a holding before saving it. */
data class MarketQuote(
    val symbol: String,
    val name: String?,
    val exchange: String?,
    val price: UnitPrice,
    val quoteType: String?,
    val logoUrl: String?,
) {
    /** The asset type the web picks for the quote's kind. */
    val assetType: AssetType
        get() = when (quoteType?.uppercase()) {
            "ETF" -> AssetType.ETF
            "CRYPTOCURRENCY" -> AssetType.CRYPTO
            "MUTUALFUND" -> AssetType.FUND
            else -> AssetType.STOCK
        }
}

/** A new market-priced holding: Securo fetches the quote and records the opening buy. */
data class MarketHoldingDraft(
    val ticker: String,
    val exchange: String?,
    val name: String,
    val type: AssetType,
    val currency: CurrencyCode,
    val quantity: BigDecimal,
    /** The opening buy's price per unit; `null` buys at the live quote. */
    val unitPrice: BigDecimal?,
    val purchaseDate: LocalDate?,
    val groupId: String?,
    val logoUrl: String? = null,
)

enum class TradeKind(val wireName: String) {
    BUY("buy"),
    SELL("sell"),

    /** A stock split (Securo 0.20): units before and after, recorded in the holding's trade editor. */
    SPLIT("split"),
    ;

    companion object {
        /** Buy and sell: what Record buy / sell offers, and what a buy or sell can be changed to. */
        val EDITABLE: List<TradeKind> = listOf(BUY, SELL)

        fun fromWire(value: String): TradeKind = entries.firstOrNull { it.wireName == value } ?: BUY
    }
}

/** A buy or sell of a market-priced holding (`AssetTransactionRead`). */
data class AssetTrade(
    val id: String,
    val assetId: String,
    val kind: TradeKind,
    val quantity: BigDecimal,
    val price: UnitPrice,
    val fee: Money,
    val date: LocalDate,
    val notes: String?,
    /** From an import or a connection rather than typed. */
    val source: String,
    val assetName: String?,
    val ticker: String?,
    val logoUrl: String?,
    /** A split's units held before and after it (a 100-for-1 split is 1 → 100); `null` on buys and sells. */
    val oldUnits: Int? = null,
    val newUnits: Int? = null,
) {
    /** Quantity × price, plus the fee on a buy or minus it on a sell. */
    val total: Money
        get() {
            val gross = quantity.multiply(price.amount)
            val net = if (kind == TradeKind.BUY) gross + fee.amount else gross - fee.amount
            return Money(net.setScale(Money.SCALE, RoundingMode.HALF_EVEN), price.currency)
        }
}

/** A trade to record. A split sends only [oldUnits] and [newUnits] (with the date and notes). */
data class TradeInput(
    val kind: TradeKind,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal = BigDecimal.ZERO,
    val date: LocalDate,
    val notes: String? = null,
    val oldUnits: Int? = null,
    val newUnits: Int? = null,
)

/** A buy that finds (or creates) the ticker's holding in [groupId], like the web's "Record buy". */
data class BuyInput(
    val ticker: String,
    val trade: TradeInput,
    val name: String? = null,
    val groupId: String? = null,
)

/** The portfolio's value over time in the primary currency (`/assets/portfolio-trend`). */
data class PortfolioTrend(
    val assets: List<PortfolioAsset>,
    val points: List<PortfolioPoint>,
    val total: Money,
)

data class PortfolioAsset(
    val id: String,
    val name: String,
    val type: AssetType,
    val groupId: String?
)

data class PortfolioPoint(
    val date: LocalDate,
    val values: Map<String, BigDecimal>,
    val total: BigDecimal
)

/** One buy or sell read from an import file (`AssetOrderImport`); sent back unchanged to import. */
data class ImportOrder(
    val row: Int,
    val ticker: String,
    val date: LocalDate,
    val kind: TradeKind,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val fee: BigDecimal,
    val currency: String?,
    val name: String?,
    val notes: String?,
    val externalId: String?,
)

data class ImportRowError(
    val row: Int,
    val reason: String,
    val ticker: String?,
    val detail: String?
)

data class ImportWarning(val ticker: String, val reason: String, val wallet: String?)

data class ImportPreview(
    val orders: List<ImportOrder>,
    val errors: List<ImportRowError>,
    val warnings: List<ImportWarning>,
    /** The file's headers, to map columns when [parseError] says it couldn't read them. */
    val csvColumns: List<String>,
    val parseError: String?,
    val holdingsCreated: Int,
    val holdingsMatched: Int,
    val skipped: Int,
)

data class ImportResult(
    val imported: Int,
    val skipped: Int,
    val holdingsCreated: Int,
    val holdingsMatched: Int,
    val errors: List<ImportRowError>,
    /** The history entry Securo wrote (`null` when nothing was imported). */
    val importLogId: String? = null,
)

/** A past broker order import (Securo's import log with entity `asset_orders`). */
data class AssetImportLog(
    val id: String,
    val fileName: String,
    val format: String,
    val orderCount: Int,
    /** Epoch milliseconds; 0 when Securo sent no readable time. */
    val createdAt: Long,
)

/** Columns an import file can map, by Securo's names; the first four are required. */
val ImportFields = listOf(
    "ticker",
    "date",
    "quantity",
    "price",
    "fee",
    "kind",
    "currency",
    "name",
    "notes",
    "external_id"
)

enum class AssetsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    READ_ONLY,
    NOT_FOUND,
    REJECTED,
    SERVER_ERROR,

    /** The server's answer (a download) was larger than the app accepts. */
    TOO_LARGE,

    /** The market data provider is busy (Securo's 429): try again in a minute. */
    RATE_LIMITED,

    /** The server is an older Securo without this action (refreshing every price, ordering wallets). */
    UNSUPPORTED,
}

sealed interface AssetsResult<out T> {
    data class Success<T>(val value: T) : AssetsResult<T>

    data class Failure(val error: AssetsError, val message: String? = null) : AssetsResult<Nothing>
}

/**
 * Bridge to the assets feature. Offline-first: wallets, holdings and each opened holding's value
 * history are cached; changes are queued and reach the server on the next sync. Market prices need
 * the server ([refreshPrice]).
 */
/** Securo 0.21's bulk price re-quote outcome: how many holdings were updated, skipped or rate-limited. */
data class PriceRefreshResult(val refreshed: Int, val skipped: Int, val rateLimited: Int)

interface AssetsRepository {
    /** Every holding, archived ones included, in the server's order (position, then name). */
    fun observeAssets(): Flow<List<Asset>>

    fun observeAsset(id: String): Flow<Asset?>

    fun observeGroups(): Flow<List<AssetGroup>>

    /** Newest first. Downloaded by [refreshValues]. */
    fun observeValues(assetId: String): Flow<List<AssetValue>>

    /** Pushes local changes, then pulls wallets and holdings. */
    suspend fun refresh(): AssetsResult<Unit>

    /** Pushes local changes, then pulls one holding's value history. */
    suspend fun refreshValues(assetId: String): AssetsResult<Unit>

    suspend fun createAsset(draft: AssetDraft): AssetsResult<String>

    suspend fun updateAsset(id: String, draft: AssetDraft): AssetsResult<Unit>

    /** Archives or restores one holding and nothing else (the list's Undo after archiving). */
    suspend fun setArchived(id: String, archived: Boolean)

    suspend fun deleteAsset(id: String)

    suspend fun addValue(assetId: String, amount: BigDecimal, date: LocalDate)

    suspend fun deleteValue(valueId: String)

    suspend fun createGroup(name: String, color: String): AssetsResult<String>

    suspend fun updateGroup(id: String, name: String, color: String)

    /** Its holdings become ungrouped. */
    suspend fun deleteGroup(id: String)

    /**
     * Securo 0.23: puts the wallets in the order of [ids] (online only, like the web). Wallets not
     * on the server yet keep their places until they sync.
     */
    suspend fun orderGroups(ids: List<String>): AssetsResult<Unit>

    /** Asks Securo for a market-priced holding's latest price (online only). */
    suspend fun refreshPrice(id: String): AssetsResult<Unit>

    /**
     * Securo 0.21: re-quotes every market-priced holding of the workspace at once (online only),
     * then reloads them. Returns how many were [refreshed], [skipped] or [rateLimited].
     */
    suspend fun refreshAllPrices(): AssetsResult<PriceRefreshResult>

    /**
     * Securo 0.23's Performance tab (online only): the portfolio's return over [period] next to up
     * to five [benchmarks]; `null` from older servers.
     */
    suspend fun performance(
        period: PerformancePeriod,
        benchmarks: List<Benchmark>,
        method: PerformanceMethod = PerformanceMethod.TIME_WEIGHTED,
    ): AssetsResult<PortfolioPerformance?>

    /** The portfolio's net invested amount over time (Securo 0.24); `null` from an older server. */
    suspend fun portfolioInvested(): AssetsResult<List<InvestedPoint>?>

    /** Archived holdings by wallet (Securo 0.24); `null` from an older server, which can't tell or reorder holdings. */
    suspend fun archivedHoldings(): AssetsResult<ArchivedHoldings?>

    /** The holdings of one wallet (or of none) in this order (Securo 0.24); online only, like the wallets. */
    suspend fun orderAssets(ids: List<String>): AssetsResult<Unit>

    /** Indices, ETFs, stocks or crypto to compare with; empty when the server turned comparison off. */
    suspend fun searchBenchmarks(query: String): AssetsResult<List<Benchmark>>

    /** Moves a holding to another wallet (or none); works offline. */
    suspend fun moveToGroup(assetId: String, groupId: String?)

    // --- Market data and ledgers: online only, Securo does the math ---

    suspend fun searchSymbols(query: String): AssetsResult<List<MarketSymbol>>

    suspend fun quote(symbol: String): AssetsResult<MarketQuote>

    /** Returns the new holding's id. */
    suspend fun createMarketHolding(draft: MarketHoldingDraft): AssetsResult<String>

    /** A holding's value over time; market-priced ones are rebuilt from their buys and sells. */
    suspend fun valueTrend(assetId: String): AssetsResult<List<Pair<LocalDate, BigDecimal>>>

    /** Newest first. */
    suspend fun trades(assetId: String): AssetsResult<List<AssetTrade>>

    /** Every buy and sell in the workspace, newest first. */
    suspend fun allTrades(kind: TradeKind? = null): AssetsResult<List<AssetTrade>>

    /** Securo recomputes the position (and refuses selling more than is held). */
    suspend fun addTrade(assetId: String, input: TradeInput): AssetsResult<Unit>

    suspend fun updateTrade(tradeId: String, input: TradeInput): AssetsResult<Unit>

    suspend fun deleteTrade(tradeId: String): AssetsResult<Unit>

    suspend fun buy(input: BuyInput): AssetsResult<Unit>

    /** Kept in memory after the first download; [refresh] asks again. */
    suspend fun portfolioTrend(refresh: Boolean = false): AssetsResult<PortfolioTrend>

    /** Reads a CSV of buys and sells and says what importing it would do. Writes nothing. */
    suspend fun previewImport(
        file: ByteArray,
        fileName: String,
        columnMapping: Map<String, String>?,
        dateFormat: String?,
        groupId: String?,
    ): AssetsResult<ImportPreview>

    suspend fun importOrders(
        orders: List<ImportOrder>,
        groupId: String?,
        fileName: String?
    ): AssetsResult<ImportResult>

    /** Securo's starter CSV. */
    suspend fun importTemplate(): AssetsResult<ByteArray>

    /** Past broker order imports, newest first (online only). */
    suspend fun importHistory(): AssetsResult<List<AssetImportLog>>

    /** Takes back an order import: Securo deletes its orders and recomputes the holdings; then the cache refreshes. */
    suspend fun undoImport(importId: String): AssetsResult<Unit>

    suspend fun discardLocalChanges(assetId: String)
}
