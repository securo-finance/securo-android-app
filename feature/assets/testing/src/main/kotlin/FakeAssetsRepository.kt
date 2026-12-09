package com.usesecuro.feature.assets.testing

import com.usesecuro.feature.assets.repositoryapi.ArchivedHoldings
import com.usesecuro.feature.assets.repositoryapi.InvestedPoint
import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetImportLog
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.BuyInput
import com.usesecuro.feature.assets.repositoryapi.ImportOrder
import com.usesecuro.feature.assets.repositoryapi.ImportPreview
import com.usesecuro.feature.assets.repositoryapi.ImportResult
import com.usesecuro.feature.assets.repositoryapi.MarketHoldingDraft
import com.usesecuro.feature.assets.repositoryapi.MarketQuote
import com.usesecuro.feature.assets.repositoryapi.MarketSymbol
import com.usesecuro.feature.assets.repositoryapi.PortfolioTrend
import com.usesecuro.feature.assets.repositoryapi.PriceRefreshResult
import com.usesecuro.feature.assets.repositoryapi.TradeInput
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.AssetDraft
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetValue
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Test double for [AssetsRepository]. */
class FakeAssetsRepository : AssetsRepository {
    val assets = MutableStateFlow<List<Asset>>(emptyList())
    val groups = MutableStateFlow<List<AssetGroup>>(emptyList())
    val values = MutableStateFlow<Map<String, List<AssetValue>>>(emptyMap())

    var nextRefreshResult: AssetsResult<Unit> = AssetsResult.Success(Unit)
    val created = mutableListOf<AssetDraft>()
    val updated = mutableListOf<Pair<String, AssetDraft>>()
    val addedValues = mutableListOf<Triple<String, BigDecimal, LocalDate>>()

    override fun observeAssets(): Flow<List<Asset>> = assets

    override fun observeAsset(id: String): Flow<Asset?> = assets.map { all -> all.firstOrNull { it.id == id } }

    override fun observeGroups(): Flow<List<AssetGroup>> = groups

    override fun observeValues(assetId: String): Flow<List<AssetValue>> = values.map { it[assetId].orEmpty() }

    override suspend fun refresh(): AssetsResult<Unit> = nextRefreshResult

    override suspend fun refreshValues(assetId: String): AssetsResult<Unit> = nextRefreshResult

    var nextPriceRefresh: AssetsResult<PriceRefreshResult> = AssetsResult.Success(PriceRefreshResult(0, 0, 0))

    override suspend fun refreshAllPrices(): AssetsResult<PriceRefreshResult> = nextPriceRefresh

    override suspend fun createAsset(draft: AssetDraft): AssetsResult<String> {
        created += draft
        return AssetsResult.Success("local-${created.size}")
    }

    override suspend fun updateAsset(id: String, draft: AssetDraft): AssetsResult<Unit> {
        updated += id to draft
        return AssetsResult.Success(Unit)
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        assets.value = assets.value.map { if (it.id == id) it.copy(isArchived = archived) else it }
    }

    override suspend fun deleteAsset(id: String) {
        assets.value = assets.value.filterNot { it.id == id }
    }

    override suspend fun addValue(assetId: String, amount: BigDecimal, date: LocalDate) {
        addedValues += Triple(assetId, amount, date)
    }

    override suspend fun deleteValue(valueId: String) = Unit

    override suspend fun createGroup(name: String, color: String): AssetsResult<String> = AssetsResult.Success("local-group")

    override suspend fun updateGroup(id: String, name: String, color: String) = Unit

    override suspend fun deleteGroup(id: String) {
        groups.value = groups.value.filterNot { it.id == id }
    }

    var nextOrderResult: AssetsResult<Unit> = AssetsResult.Success(Unit)

    override suspend fun orderGroups(ids: List<String>): AssetsResult<Unit> = nextOrderResult.also { result ->
        if (result is AssetsResult.Success) groups.value = groups.value.sortedBy { ids.indexOf(it.id).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
    }

    override suspend fun refreshPrice(id: String): AssetsResult<Unit> = AssetsResult.Success(Unit)

    override suspend fun discardLocalChanges(assetId: String) = Unit

    var nextPerformance: AssetsResult<PortfolioPerformance?> = AssetsResult.Success(null)
    val performanceRequests = mutableListOf<Pair<PerformancePeriod, List<Benchmark>>>()
    var benchmarkMatches: List<Benchmark> = emptyList()

    /** The method of each performance request. */
    val performanceMethods = mutableListOf<PerformanceMethod>()

    override suspend fun performance(
        period: PerformancePeriod,
        benchmarks: List<Benchmark>,
        method: PerformanceMethod,
    ): AssetsResult<PortfolioPerformance?> {
        performanceRequests += period to benchmarks
        performanceMethods += method
        return nextPerformance
    }

    /** `null`: a server before 0.24. */
    var invested: List<InvestedPoint>? = emptyList()
    var archived: ArchivedHoldings? = ArchivedHoldings(0, emptyMap(), 0)
    val assetOrders = mutableListOf<List<String>>()

    override suspend fun portfolioInvested(): AssetsResult<List<InvestedPoint>?> = AssetsResult.Success(invested)

    override suspend fun archivedHoldings(): AssetsResult<ArchivedHoldings?> = AssetsResult.Success(archived)

    override suspend fun orderAssets(ids: List<String>): AssetsResult<Unit> = nextOrderResult.also { result ->
        if (result is AssetsResult.Success) assetOrders += ids
    }

    override suspend fun searchBenchmarks(query: String): AssetsResult<List<Benchmark>> =
        AssetsResult.Success(benchmarkMatches.filter { it.symbol.contains(query, ignoreCase = true) || it.name.contains(query, ignoreCase = true) })

    override suspend fun moveToGroup(assetId: String, groupId: String?) {
        assets.value = assets.value.map { if (it.id == assetId) it.copy(groupId = groupId) else it }
    }

    var symbols: List<MarketSymbol> = emptyList()
    var nextQuote: AssetsResult<MarketQuote> = AssetsResult.Failure(AssetsError.NOT_FOUND)
    var trades: List<AssetTrade> = emptyList()
    var nextTradeResult: AssetsResult<Unit> = AssetsResult.Success(Unit)
    var portfolio: AssetsResult<PortfolioTrend> = AssetsResult.Failure(AssetsError.OFFLINE)
    var nextPreview: AssetsResult<ImportPreview> = AssetsResult.Failure(AssetsError.OFFLINE)
    val marketHoldings = mutableListOf<MarketHoldingDraft>()
    val addedTrades = mutableListOf<Pair<String, TradeInput>>()
    val buys = mutableListOf<BuyInput>()
    val previews = mutableListOf<Map<String, String>?>()
    val imports = mutableListOf<List<ImportOrder>>()
    var nextImport: AssetsResult<ImportResult>? = null
    var history: AssetsResult<List<AssetImportLog>> = AssetsResult.Success(emptyList())
    var nextUndo: AssetsResult<Unit> = AssetsResult.Success(Unit)
    val undone = mutableListOf<String>()

    override suspend fun searchSymbols(query: String): AssetsResult<List<MarketSymbol>> = AssetsResult.Success(symbols)

    override suspend fun quote(symbol: String): AssetsResult<MarketQuote> = nextQuote

    override suspend fun createMarketHolding(draft: MarketHoldingDraft): AssetsResult<String> {
        marketHoldings += draft
        return AssetsResult.Success("srv-market")
    }

    override suspend fun valueTrend(assetId: String): AssetsResult<List<Pair<LocalDate, BigDecimal>>> = AssetsResult.Success(emptyList())

    override suspend fun trades(assetId: String): AssetsResult<List<AssetTrade>> = AssetsResult.Success(trades.filter { it.assetId == assetId })

    override suspend fun allTrades(kind: TradeKind?): AssetsResult<List<AssetTrade>> = AssetsResult.Success(trades.filter { kind == null || it.kind == kind })

    override suspend fun addTrade(assetId: String, input: TradeInput): AssetsResult<Unit> {
        addedTrades += assetId to input
        return nextTradeResult
    }

    override suspend fun updateTrade(tradeId: String, input: TradeInput): AssetsResult<Unit> = nextTradeResult

    override suspend fun deleteTrade(tradeId: String): AssetsResult<Unit> = nextTradeResult

    override suspend fun buy(input: BuyInput): AssetsResult<Unit> {
        buys += input
        return nextTradeResult
    }

    override suspend fun portfolioTrend(refresh: Boolean): AssetsResult<PortfolioTrend> = portfolio

    override suspend fun previewImport(
        file: ByteArray,
        fileName: String,
        columnMapping: Map<String, String>?,
        dateFormat: String?,
        groupId: String?,
    ): AssetsResult<ImportPreview> {
        previews += columnMapping
        return nextPreview
    }

    override suspend fun importOrders(orders: List<ImportOrder>, groupId: String?, fileName: String?): AssetsResult<ImportResult> {
        imports += orders
        return nextImport ?: AssetsResult.Success(ImportResult(orders.size, 0, 1, 0, emptyList(), "log-1"))
    }

    override suspend fun importTemplate(): AssetsResult<ByteArray> = AssetsResult.Success("ticker*,date*,quantity*,price*".toByteArray())

    override suspend fun importHistory(): AssetsResult<List<AssetImportLog>> = history

    override suspend fun undoImport(importId: String): AssetsResult<Unit> {
        undone += importId
        return nextUndo
    }
}
