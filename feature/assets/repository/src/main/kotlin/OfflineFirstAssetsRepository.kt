package com.usesecuro.feature.assets.repository

import com.usesecuro.feature.assets.repositoryapi.ArchivedHoldings
import com.usesecuro.feature.assets.repositoryapi.InvestedPoint
import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.assets.data.local.AssetDao
import com.usesecuro.feature.assets.data.local.AssetEntity
import com.usesecuro.feature.assets.data.local.AssetGroupEntity
import com.usesecuro.feature.assets.data.local.AssetValueEntity
import com.usesecuro.feature.assets.data.local.LOCAL_ID_PREFIX
import com.usesecuro.feature.assets.data.remote.AssetTradeDto
import com.usesecuro.feature.assets.data.remote.AssetsRemoteDataSource
import com.usesecuro.feature.assets.data.remote.BuyDto
import com.usesecuro.feature.assets.data.remote.ImportOrderDto
import com.usesecuro.feature.assets.data.remote.ImportRequestDto
import com.usesecuro.feature.assets.data.remote.ImportRowErrorDto
import com.usesecuro.feature.assets.data.remote.TradeWriteDto
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetDraft
import com.usesecuro.feature.assets.repositoryapi.AssetImportLog
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.AssetValue
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.PriceRefreshResult
import com.usesecuro.feature.assets.repositoryapi.BuyInput
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthRule
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.ImportOrder
import com.usesecuro.feature.assets.repositoryapi.ImportPreview
import com.usesecuro.feature.assets.repositoryapi.ImportResult
import com.usesecuro.feature.assets.repositoryapi.ImportRowError
import com.usesecuro.feature.assets.repositoryapi.ImportWarning
import com.usesecuro.feature.assets.repositoryapi.MarketHoldingDraft
import com.usesecuro.feature.assets.repositoryapi.MarketQuote
import com.usesecuro.feature.assets.repositoryapi.MarketSymbol
import com.usesecuro.feature.assets.repositoryapi.PortfolioAsset
import com.usesecuro.feature.assets.repositoryapi.PortfolioPoint
import com.usesecuro.feature.assets.repositoryapi.PortfolioTrend
import com.usesecuro.feature.assets.repositoryapi.TradeInput
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

/**
 * Offline-first wallets, holdings and value history. Securo values growth-rule and market-priced
 * holdings; the app caches what it last saw, queues changes, and keeps a holding's current value in
 * step with values added on the device until the server answers.
 */
@Singleton
internal class OfflineFirstAssetsRepository @Inject constructor(
    private val dao: AssetDao,
    private val remote: AssetsRemoteDataSource,
    private val accountsRepository: AccountsRepository,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : AssetsRepository, Syncable {

    private val syncMutex = Mutex()

    override fun observeAssets(): Flow<List<Asset>> =
        combine(
            dao.observeAssets(),
            accountsRepository.primaryCurrency
        ) { rows, primary -> rows.map { it.toModel(primary) } }

    override fun observeAsset(id: String): Flow<Asset?> =
        combine(
            dao.observeAsset(id),
            accountsRepository.primaryCurrency
        ) { row, primary -> row?.toModel(primary) }

    override fun observeGroups(): Flow<List<AssetGroup>> =
        dao.observeGroups().map { rows -> rows.map { it.toModel() } }

    override fun observeValues(assetId: String): Flow<List<AssetValue>> =
        combine(dao.observeValues(assetId), dao.observeAsset(assetId)) { rows, asset ->
            val currency = CurrencyCode(asset?.currency ?: DEFAULT_CURRENCY)
            rows.map { it.toModel(currency) }
        }

    override suspend fun refresh(): AssetsResult<Unit> = activity.track {
        syncMutex.withLock {
            push()?.let { return@withLock it }
            pull()
        }
    }

    override suspend fun refreshValues(assetId: String): AssetsResult<Unit> = activity.track {
        syncMutex.withLock {
            push()?.let { return@withLock it }
            // Offline-created holdings have no server history yet.
            if (assetId.startsWith(LOCAL_ID_PREFIX)) return@withLock AssetsResult.Success(Unit)
            when (val values = remote.fetchValues(assetId)) {
                is AssetsResult.Failure -> values
                is AssetsResult.Success -> {
                    dao.replaceValuesWithServer(assetId, values.value)
                    AssetsResult.Success(Unit)
                }
            }
        }
    }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() is AssetsResult.Success
    }

    override suspend fun pushChanges(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return syncMutex.withLock { push() == null }
    }

    // --- Holdings ---

    override suspend fun createAsset(draft: AssetDraft): AssetsResult<String> {
        val manual = draft.valuationMethod == ValuationMethod.MANUAL
        val base = AssetEntity(
            id = LOCAL_ID_PREFIX + UUID.randomUUID(),
            name = "",
            type = draft.type.wireName,
            currency = draft.currency.value,
            valuationMethod = draft.valuationMethod.wireName,
            units = null,
            groupId = null,
            currentValue = null,
            currentValuePrimary = null,
            gainLoss = null,
            purchaseDate = null,
            purchasePrice = null,
            sellDate = null,
            sellPrice = null,
            growthType = null,
            growthRate = null,
            growthFrequency = null,
            growthStartDate = null,
            isArchived = false,
            position = 0,
            ticker = null,
            lastPrice = null,
            source = "manual",
            transactionCount = 0,
            syncState = SyncState.PENDING_CREATE,
            initialValue = draft.currentValue?.money()?.takeIf { manual },
        ).withDraft(draft)
        // Until the server values it: the first value, or the purchase price.
        val value = base.initialValue ?: base.purchasePrice
        dao.upsertAsset(base.copy(currentValue = value, gainLoss = gain(value, base.purchasePrice)))
        syncRequester.requestSync()
        return AssetsResult.Success(base.id)
    }

    override suspend fun updateAsset(id: String, draft: AssetDraft): AssetsResult<Unit> {
        val row = dao.getAsset(id) ?: return AssetsResult.Failure(AssetsError.NOT_FOUND)
        val updated = if (row.valuationMethod == ValuationMethod.MARKET_PRICE.wireName) {
            row.copy(
                name = draft.name.trim(),
                type = draft.type.wireName,
                groupId = draft.groupId,
                isArchived = draft.isArchived
            )
        } else {
            row.withDraft(draft)
        }
        val growthChanged =
            updated.growthType != row.growthType || updated.growthRate != row.growthRate ||
                    updated.growthFrequency != row.growthFrequency || updated.growthStartDate != row.growthStartDate ||
                    updated.purchasePrice != row.purchasePrice || updated.purchaseDate != row.purchaseDate
        val regenerate =
            row.regenerateGrowth || (updated.valuationMethod == ValuationMethod.GROWTH_RULE.wireName && growthChanged)
        dao.upsertAsset(
            updated.copy(
                regenerateGrowth = regenerate && row.syncState != SyncState.PENDING_CREATE,
                gainLoss = gain(updated.currentValue, updated.purchasePrice),
            ).pending(),
        )
        syncRequester.requestSync()
        return AssetsResult.Success(Unit)
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        val row = dao.getAsset(id) ?: return
        if (row.isArchived == archived) return
        dao.upsertAsset(row.copy(isArchived = archived).pending())
        syncRequester.requestSync()
    }

    override suspend fun deleteAsset(id: String) {
        val row = dao.getAsset(id) ?: return
        if (row.isLocalOnly) {
            dao.deleteAsset(id)
            dao.deleteValuesOf(id)
        } else {
            dao.upsertAsset(row.copy(syncState = SyncState.PENDING_DELETE, syncError = null))
            syncRequester.requestSync()
        }
    }

    // Online changes whose answer is cached are tracked as sync activity: a workspace switch
    // waits, and the answer lands in the workspace it was asked in.
    override suspend fun refreshPrice(id: String): AssetsResult<Unit> = activity.track {
        when (val result = remote.refreshPrice(id)) {
            is AssetsResult.Failure -> result
            is AssetsResult.Success -> {
                if (dao.getAsset(id)?.syncState == SyncState.SYNCED) dao.upsertAsset(result.value)
                AssetsResult.Success(Unit)
            }
        }
    }

    override suspend fun refreshAllPrices(): AssetsResult<PriceRefreshResult> = activity.track {
        when (val result = remote.refreshAllPrices()) {
            is AssetsResult.Failure -> result
            is AssetsResult.Success -> {
                // Prices changed server-side for every market holding: pull the updated list.
                refresh()
                val dto = result.value
                AssetsResult.Success(PriceRefreshResult(dto.refreshed, dto.skipped, dto.rateLimited))
            }
        }
    }

    override suspend fun performance(
        period: PerformancePeriod,
        benchmarks: List<Benchmark>,
        method: PerformanceMethod,
    ): AssetsResult<PortfolioPerformance?> = remote.performance(period, benchmarks, method)

    override suspend fun portfolioInvested(): AssetsResult<List<InvestedPoint>?> = remote.portfolioInvested()

    override suspend fun archivedHoldings(): AssetsResult<ArchivedHoldings?> = remote.archivedHoldings()

    override suspend fun orderAssets(ids: List<String>): AssetsResult<Unit> {
        val onServer = ids.filterNot { it.startsWith(LOCAL_ID_PREFIX) }
        return remote.orderAssets(onServer).also { if (it is AssetsResult.Success) dao.orderAssets(ids) }
    }

    override suspend fun searchBenchmarks(query: String): AssetsResult<List<Benchmark>> = remote.searchBenchmarks(query)

    override suspend fun moveToGroup(assetId: String, groupId: String?) {
        val row = dao.getAsset(assetId) ?: return
        dao.upsertAsset(row.copy(groupId = groupId).pending())
        syncRequester.requestSync()
    }

    // --- Market data and ledgers (online) ---

    @Volatile
    private var portfolioCache: PortfolioTrend? = null

    override suspend fun searchSymbols(query: String): AssetsResult<List<MarketSymbol>> =
        remote.search(query).map { list ->
            list.map {
                MarketSymbol(
                    it.symbol,
                    it.name,
                    it.exchange,
                    it.quoteType
                )
            }
        }

    override suspend fun quote(symbol: String): AssetsResult<MarketQuote> =
        remote.quote(symbol).map {
            MarketQuote(
                it.symbol,
                it.name,
                it.exchange,
                UnitPrice(it.price, CurrencyCode(it.currency)),
                it.quoteType,
                it.logoUrl
            )
        }

    override suspend fun createMarketHolding(draft: MarketHoldingDraft): AssetsResult<String> =
        activity.track { createMarket(draft) }

    private suspend fun createMarket(draft: MarketHoldingDraft): AssetsResult<String> {
        // Its wallet must exist on the server first.
        syncMutex.withLock { push() }?.let { return it }
        val groupId = draft.groupId?.let { id -> if (id.startsWith(LOCAL_ID_PREFIX)) null else id }
        val body = buildJsonObject {
            put("name", JsonPrimitive(draft.name.trim().ifEmpty { draft.ticker }))
            put("type", JsonPrimitive(draft.type.wireName))
            put("currency", JsonPrimitive(draft.currency.value))
            put("valuation_method", JsonPrimitive(ValuationMethod.MARKET_PRICE.wireName))
            put("ticker", JsonPrimitive(draft.ticker.trim().uppercase()))
            draft.exchange?.let { put("ticker_exchange", JsonPrimitive(it)) }
            put("units", JsonUnquotedLiteral(draft.quantity.toPlainString()))
            draft.unitPrice?.let { put("unit_price", JsonUnquotedLiteral(it.toPlainString())) }
            draft.purchaseDate?.let { put("purchase_date", JsonPrimitive(it.toString())) }
            put("group_id", groupId?.let(::JsonPrimitive) ?: JsonNull)
        }
        return when (val created = remote.createMarketHolding(body)) {
            is AssetsResult.Failure -> created
            is AssetsResult.Success -> {
                dao.upsertAsset(created.value)
                portfolioCache = null
                AssetsResult.Success(created.value.id)
            }
        }
    }

    override suspend fun valueTrend(assetId: String): AssetsResult<List<Pair<LocalDate, BigDecimal>>> =
        remote.valueTrend(assetId)
            .map { points -> points.map { LocalDate.parse(it.date.take(ISO_DATE_LENGTH)) to it.amount } }

    override suspend fun trades(assetId: String): AssetsResult<List<AssetTrade>> =
        remote.trades(assetId).map { it.toTrades(assetId) }

    override suspend fun allTrades(kind: TradeKind?): AssetsResult<List<AssetTrade>> =
        remote.allTrades(kind?.wireName).map { it.toTrades(null) }

    private suspend fun List<AssetTradeDto>.toTrades(assetId: String?): List<AssetTrade> {
        val fallback = assetId?.let { dao.getAsset(it)?.currency }
        return map { dto ->
            val currency = CurrencyCode(
                dto.currency ?: fallback ?: dao.getAsset(dto.assetId)?.currency ?: DEFAULT_CURRENCY
            )
            AssetTrade(
                id = dto.id,
                assetId = dto.assetId,
                kind = TradeKind.fromWire(dto.kind),
                quantity = dto.quantity,
                price = UnitPrice(dto.price, currency),
                fee = Money(dto.fee.money(), currency),
                date = LocalDate.parse(dto.date.take(ISO_DATE_LENGTH)),
                notes = dto.notes,
                source = dto.source,
                assetName = dto.assetName,
                ticker = dto.ticker,
                logoUrl = dto.logoUrl,
                oldUnits = dto.oldUnits,
                newUnits = dto.newUnits,
            )
        }.sortedWith(compareByDescending<AssetTrade> { it.date }.thenByDescending { it.id })
    }

    override suspend fun addTrade(assetId: String, input: TradeInput): AssetsResult<Unit> =
        activity.track { afterTrade(remote.addTrade(assetId, input.toDto())) }

    override suspend fun updateTrade(tradeId: String, input: TradeInput): AssetsResult<Unit> =
        activity.track { afterTrade(remote.updateTrade(tradeId, input.toDto())) }

    override suspend fun deleteTrade(tradeId: String): AssetsResult<Unit> =
        activity.track { afterTrade(remote.deleteTrade(tradeId)) }

    override suspend fun buy(input: BuyInput): AssetsResult<Unit> = activity.track { buyNow(input) }

    private suspend fun buyNow(input: BuyInput): AssetsResult<Unit> {
        syncMutex.withLock { push() }?.let { return it }
        val trade = input.trade
        val body = BuyDto(
            ticker = input.ticker.trim().uppercase(),
            quantity = trade.quantity,
            price = trade.price,
            fee = trade.fee,
            date = trade.date.toString(),
            name = input.name?.takeIf { it.isNotBlank() },
            groupId = input.groupId?.takeUnless { it.startsWith(LOCAL_ID_PREFIX) },
            notes = trade.notes?.takeIf { it.isNotBlank() },
        )
        return afterTrade(remote.buy(body))
    }

    /** Securo answers a ledger change with the recomputed holding. */
    private suspend fun afterTrade(result: AssetsResult<AssetEntity>): AssetsResult<Unit> =
        when (result) {
            is AssetsResult.Failure -> result
            is AssetsResult.Success -> {
                val local = dao.getAsset(result.value.id)
                if (local == null || local.syncState == SyncState.SYNCED) dao.upsertAsset(result.value)
                portfolioCache = null
                AssetsResult.Success(Unit)
            }
        }

    override suspend fun portfolioTrend(refresh: Boolean): AssetsResult<PortfolioTrend> {
        if (!refresh) portfolioCache?.let { return AssetsResult.Success(it) }
        val primary = accountsRepository.primaryCurrency.first() ?: CurrencyCode(DEFAULT_CURRENCY)
        return remote.portfolioTrend().map { parsePortfolioTrend(it, primary) }.also { result ->
            if (result is AssetsResult.Success) portfolioCache = result.value
        }
    }

    override suspend fun previewImport(
        file: ByteArray,
        fileName: String,
        columnMapping: Map<String, String>?,
        dateFormat: String?,
        groupId: String?,
    ): AssetsResult<ImportPreview> {
        val mapping = columnMapping?.takeIf { it.isNotEmpty() }?.let { map ->
            buildJsonObject {
                map.forEach { (field, column) ->
                    put(
                        field,
                        JsonPrimitive(column)
                    )
                }
            }.toString()
        }
        return remote.importPreview(
            file,
            fileName,
            mapping,
            dateFormat,
            groupId?.takeUnless { it.startsWith(LOCAL_ID_PREFIX) }).map { dto ->
            ImportPreview(
                orders = dto.orders.map { it.toModel() },
                errors = dto.errors.map { it.toModel() },
                warnings = dto.warnings.map { ImportWarning(it.ticker, it.reason, it.wallet) },
                csvColumns = dto.csvColumns,
                parseError = dto.parseError,
                holdingsCreated = dto.holdingsCreated,
                holdingsMatched = dto.holdingsMatched,
                skipped = dto.skipped,
            )
        }
    }

    override suspend fun importOrders(
        orders: List<ImportOrder>,
        groupId: String?,
        fileName: String?
    ): AssetsResult<ImportResult> =
        activity.track { importNow(orders, groupId, fileName) }

    private suspend fun importNow(
        orders: List<ImportOrder>,
        groupId: String?,
        fileName: String?
    ): AssetsResult<ImportResult> {
        syncMutex.withLock { push() }?.let { return it }
        val body = ImportRequestDto(
            orders.map { it.toDto() },
            groupId?.takeUnless { it.startsWith(LOCAL_ID_PREFIX) },
            fileName
        )
        val result = remote.importOrders(body).map { dto ->
            ImportResult(
                dto.imported,
                dto.skipped,
                dto.holdingsCreated,
                dto.holdingsMatched,
                dto.errors.map { it.toModel() },
                dto.importLogId
            )
        }
        if (result is AssetsResult.Success) {
            portfolioCache = null
            // The new holdings and positions.
            refresh()
        }
        return result
    }

    override suspend fun importTemplate(): AssetsResult<ByteArray> = remote.importTemplate()

    override suspend fun importHistory(): AssetsResult<List<AssetImportLog>> =
        remote.importLogs().map { logs ->
            // The same list holds bank statement imports, which belong to the imports feature.
            logs.filter { it.entity == ORDERS_ENTITY }
                .map {
                    AssetImportLog(
                        it.id,
                        it.filename,
                        it.format,
                        it.transactionCount,
                        parseInstant(it.createdAt)
                    )
                }
                .sortedByDescending { it.createdAt }
        }

    override suspend fun undoImport(importId: String): AssetsResult<Unit> = activity.track {
        val result = remote.deleteImportLog(importId)
        if (result is AssetsResult.Success) {
            portfolioCache = null
            // Holdings the import created are gone and the others have new positions.
            refresh()
        }
        result
    }

    override suspend fun discardLocalChanges(assetId: String) {
        val row = dao.getAsset(assetId) ?: return
        if (row.isLocalOnly) {
            dao.deleteAsset(assetId)
            dao.deleteValuesOf(assetId)
        } else {
            dao.upsertAsset(
                row.copy(
                    syncState = SyncState.SYNCED,
                    syncError = null,
                    regenerateGrowth = false
                )
            )
            refresh()
        }
    }

    // --- Values ---

    override suspend fun addValue(assetId: String, amount: BigDecimal, date: LocalDate) {
        val value = AssetValueEntity(
            id = LOCAL_ID_PREFIX + UUID.randomUUID(),
            assetId = assetId,
            amount = amount.money(),
            date = date.toString(),
            source = "manual",
            syncState = SyncState.PENDING_CREATE,
        )
        dao.upsertValue(value)
        followLatestValue(assetId)
        syncRequester.requestSync()
    }

    override suspend fun deleteValue(valueId: String) {
        val value = dao.getValue(valueId) ?: return
        if (value.isLocalOnly) dao.deleteValue(valueId) else dao.upsertValue(value.copy(syncState = SyncState.PENDING_DELETE))
        followLatestValue(value.assetId)
        syncRequester.requestSync()
    }

    /** Manual and growth-rule holdings are worth their latest value (market ones follow the price). */
    private suspend fun followLatestValue(assetId: String) {
        val asset = dao.getAsset(assetId) ?: return
        if (asset.valuationMethod == ValuationMethod.MARKET_PRICE.wireName) return
        val latest =
            dao.values(assetId).firstOrNull()?.amount ?: asset.initialValue ?: asset.purchasePrice
        dao.upsertAsset(
            asset.copy(
                currentValue = latest,
                gainLoss = gain(latest, asset.purchasePrice),
                // The converted value is the server's; drop it rather than show a stale one.
                currentValuePrimary = asset.currentValuePrimary.takeIf { latest == asset.currentValue },
            ),
        )
    }

    // --- Wallets ---

    override suspend fun createGroup(name: String, color: String): AssetsResult<String> {
        val group = AssetGroupEntity(
            id = LOCAL_ID_PREFIX + UUID.randomUUID(),
            name = name.trim(),
            icon = WALLET_ICON,
            color = color,
            position = 0,
            source = "manual",
            institutionName = null,
            syncState = SyncState.PENDING_CREATE,
        )
        dao.upsertGroup(group)
        syncRequester.requestSync()
        return AssetsResult.Success(group.id)
    }

    override suspend fun updateGroup(id: String, name: String, color: String) {
        val group = dao.getGroup(id) ?: return
        val state =
            if (group.syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE
        dao.upsertGroup(
            group.copy(
                name = name.trim(),
                color = color,
                syncState = state,
                syncError = null
            )
        )
        syncRequester.requestSync()
    }

    override suspend fun orderGroups(ids: List<String>): AssetsResult<Unit> {
        val onServer = ids.filterNot { it.startsWith(LOCAL_ID_PREFIX) }
        return remote.orderGroups(onServer).also { if (it is AssetsResult.Success) dao.orderGroups(ids) }
    }

    override suspend fun deleteGroup(id: String) {
        val group = dao.getGroup(id) ?: return
        dao.moveAssets(id, null)
        if (group.isLocalOnly) dao.deleteGroup(id) else dao.upsertGroup(
            group.copy(
                syncState = SyncState.PENDING_DELETE,
                syncError = null
            )
        )
        syncRequester.requestSync()
    }

    // --- Sync ---

    private fun AssetEntity.pending() =
        copy(
            syncState = if (syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE,
            syncError = null
        )

    /** Wallets first (holdings point at them), then holdings (values point at them), then values. */
    private suspend fun push(): AssetsResult.Failure? {
        for (group in dao.pendingGroups()) {
            val result: AssetsResult<*> = when (group.syncState) {
                SyncState.PENDING_CREATE -> remote.createGroup(group)
                    .also { if (it is AssetsResult.Success) dao.replaceGroup(group.id, it.value) }

                SyncState.PENDING_UPDATE -> remote.updateGroup(group)
                    .also { if (it is AssetsResult.Success) dao.upsertGroup(it.value) }

                SyncState.PENDING_DELETE -> remote.deleteGroup(group.id)
                    .also { if (it is AssetsResult.Success) dao.deleteGroup(group.id) }

                SyncState.SYNCED, SyncState.CONFLICT -> continue
            }
            if (result is AssetsResult.Failure) {
                handle(result, onGone = { dao.deleteGroup(group.id) }) { error ->
                    dao.upsertGroup(
                        group.copy(syncState = SyncState.CONFLICT, syncError = error)
                    )
                }
                    ?.let { return it }
            }
        }
        for (asset in dao.pendingAssets()) {
            // Its wallet is still waiting (or was refused): try again with the next sync.
            if (asset.groupId?.startsWith(LOCAL_ID_PREFIX) == true) continue
            val result: AssetsResult<*> = when (asset.syncState) {
                SyncState.PENDING_CREATE -> remote.createAsset(asset)
                    .also { if (it is AssetsResult.Success) dao.replaceAsset(asset.id, it.value) }

                SyncState.PENDING_UPDATE -> remote.updateAsset(asset)
                    .also { if (it is AssetsResult.Success) dao.upsertAsset(it.value) }

                SyncState.PENDING_DELETE -> remote.deleteAsset(asset.id).also {
                    if (it is AssetsResult.Success) {
                        dao.deleteAsset(asset.id)
                        dao.deleteValuesOf(asset.id)
                    }
                }

                SyncState.SYNCED, SyncState.CONFLICT -> continue
            }
            if (result is AssetsResult.Failure) {
                handle(result, onGone = { dao.deleteAsset(asset.id) }) { error ->
                    dao.upsertAsset(
                        asset.copy(syncState = SyncState.CONFLICT, syncError = error)
                    )
                }
                    ?.let { return it }
            }
        }
        for (value in dao.pendingValues()) {
            if (value.assetId.startsWith(LOCAL_ID_PREFIX)) continue
            val result: AssetsResult<*> = when (value.syncState) {
                SyncState.PENDING_CREATE -> remote.addValue(value).also {
                    if (it is AssetsResult.Success) {
                        dao.deleteValue(value.id)
                        dao.upsertValue(it.value)
                    }
                }

                SyncState.PENDING_DELETE -> remote.deleteValue(value.id)
                    .also { if (it is AssetsResult.Success) dao.deleteValue(value.id) }

                else -> continue
            }
            if (result is AssetsResult.Failure) {
                // A refused value can't be fixed from the app: drop it, like the web would.
                handle(
                    result,
                    onGone = { dao.deleteValue(value.id) }) { dao.deleteValue(value.id) }?.let { return it }
            }
        }
        return null
    }

    /** Returns the failure when the sync should stop (no connection); otherwise records it. */
    private suspend fun handle(
        failure: AssetsResult.Failure,
        onGone: suspend () -> Unit,
        onRefused: suspend (String) -> Unit
    ): AssetsResult.Failure? {
        when (failure.error) {
            AssetsError.OFFLINE, AssetsError.UNTRUSTED_CERTIFICATE, AssetsError.SERVER_ERROR, AssetsError.TOO_LARGE, AssetsError.RATE_LIMITED, AssetsError.UNSUPPORTED -> return failure
            AssetsError.NOT_FOUND -> onGone()
            AssetsError.REJECTED, AssetsError.READ_ONLY -> onRefused(
                failure.message ?: failure.error.name
            )
        }
        return null
    }

    private suspend fun pull(): AssetsResult<Unit> {
        val groups = remote.fetchGroups()
        if (groups is AssetsResult.Failure) return groups
        val assets = remote.fetchAssets()
        if (assets is AssetsResult.Failure) return assets
        dao.replaceWithServer(
            (groups as AssetsResult.Success).value,
            (assets as AssetsResult.Success).value
        )
        return AssetsResult.Success(Unit)
    }

    // --- Mapping ---

    private fun AssetEntity.toModel(primary: CurrencyCode?): Asset {
        val code = CurrencyCode(currency)
        fun money(value: BigDecimal?) = value?.let { Money(it, code) }
        val growthKind = GrowthType.fromWire(growthType)
        val frequency = GrowthFrequency.fromWire(growthFrequency)
        val rate = growthRate
        val valuePrimary = if (code == primary) money(currentValue) else primary?.let { p ->
            currentValuePrimary?.let { Money(it, p) }
        }
        // The unrounded value, while it still rounds to the cached one (a local edit replaces it).
        val exact = if (code == primary) currentValueExact else currentValuePrimaryExact
        return Asset(
            id = id,
            name = name,
            type = AssetType.fromWire(type),
            currency = code,
            valuationMethod = ValuationMethod.fromWire(valuationMethod),
            units = units,
            groupId = groupId,
            currentValue = money(currentValue),
            // Same currency: the value itself (it follows local edits); otherwise Securo's conversion.
            currentValuePrimary = valuePrimary,
            currentValuePrimaryExact = exact?.takeIf { valuePrimary != null && it.money().compareTo(valuePrimary.amount) == 0 },
            gainLoss = money(gainLoss),
            purchaseDate = purchaseDate?.let(LocalDate::parse),
            purchasePrice = money(purchasePrice),
            sellDate = sellDate?.let(LocalDate::parse),
            sellPrice = money(sellPrice),
            growth = if (growthKind != null && frequency != null && rate != null) {
                GrowthRule(growthKind, rate, frequency, growthStartDate?.let(LocalDate::parse))
            } else {
                null
            },
            isArchived = isArchived,
            ticker = ticker,
            lastPrice = lastPrice?.let { UnitPrice(it, code) },
            lastPriceAtMillis = lastPriceAt?.let {
                runCatching {
                    java.time.Instant.parse(it.withZone()).toEpochMilli()
                }.getOrNull()
            },
            providerValueDate = providerValueDate?.let {
                runCatching { kotlinx.datetime.LocalDate.parse(it.substringBefore('T')) }.getOrNull()
            },
            logoUrl = logoUrl,
            averagePrice = averagePrice?.let { UnitPrice(it, code) },
            totalInvested = money(totalInvested),
            realizedGain = money(realizedGain),
            // A connection's holding, not one priced by a market provider ("yfinance"), which the user keeps.
            isSynced = connectionId != null,
            transactionCount = transactionCount,
            syncState = syncState,
            syncError = syncError,
        )
    }

    private fun AssetGroupEntity.toModel() = AssetGroup(
        id = id,
        name = name,
        color = color,
        isSynced = source != "manual",
        institutionName = institutionName,
        syncState = syncState,
        syncError = syncError,
    )

    private fun AssetValueEntity.toModel(currency: CurrencyCode) = AssetValue(
        id = id,
        assetId = assetId,
        amount = Money(amount, currency),
        date = LocalDate.parse(date),
        isFromRule = source == "rule",
        syncState = syncState,
    )

    private companion object {
        const val WALLET_ICON = "wallet"
        const val DEFAULT_CURRENCY = "USD"
    }
}

private fun BigDecimal.money(): BigDecimal = setScale(Money.SCALE, RoundingMode.HALF_EVEN)

/** Securo's timestamps may omit the zone; they are UTC. */
private fun String.withZone(): String =
    if (endsWith("Z") || Regex("""[+-]\d\d:\d\d$""").containsMatchIn(this)) this else this + "Z"

private inline fun <T, R> AssetsResult<T>.map(transform: (T) -> R): AssetsResult<R> = when (this) {
    is AssetsResult.Failure -> this
    is AssetsResult.Success -> AssetsResult.Success(transform(value))
}

private fun TradeInput.toDto(): TradeWriteDto {
    val split = kind == TradeKind.SPLIT
    return TradeWriteDto(
        kind = kind.wireName,
        quantity = quantity.takeUnless { split },
        price = price.takeUnless { split },
        fee = if (split) BigDecimal.ZERO else fee,
        date = date.toString(),
        notes = notes?.takeIf { it.isNotBlank() },
        oldUnits = oldUnits.takeIf { split },
        newUnits = newUnits.takeIf { split },
    )
}

private fun ImportOrderDto.toModel() = ImportOrder(
    row = row,
    ticker = ticker,
    date = LocalDate.parse(date.take(ISO_DATE_LENGTH)),
    kind = TradeKind.fromWire(kind),
    quantity = quantity,
    price = price,
    fee = fee,
    currency = currency,
    name = name,
    notes = notes,
    externalId = externalId,
)

private fun ImportOrder.toDto() = ImportOrderDto(
    row,
    ticker,
    date.toString(),
    kind.wireName,
    quantity,
    price,
    fee,
    currency,
    name,
    notes,
    externalId
)

private fun ImportRowErrorDto.toModel() = ImportRowError(row, reason, ticker, detail)

/** Securo's `entity` for a broker file in `/api/import-logs`. */
private const val ORDERS_ENTITY = "asset_orders"

/** Securo writes timestamps with an offset; an older row may have none (UTC). 0 when unreadable. */
internal fun parseInstant(text: String): Long = try {
    OffsetDateTime.parse(text).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        0L
    }
}

/** `{assets: [{id, name, type, group_id}], trend: [{date, <asset id>: value, _total}], total}`. */
internal fun parsePortfolioTrend(json: JsonObject, primary: CurrencyCode): PortfolioTrend {
    fun JsonElement?.decimal(): BigDecimal? =
        (this as? JsonPrimitive)?.contentOrNull?.toBigDecimalOrNull()

    val assets = (json["assets"] as? JsonArray).orEmpty().mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val id = (item["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
        PortfolioAsset(
            id = id,
            name = (item["name"] as? JsonPrimitive)?.contentOrNull ?: id,
            type = AssetType.fromWire((item["type"] as? JsonPrimitive)?.contentOrNull ?: "other"),
            groupId = (item["group_id"] as? JsonPrimitive)?.contentOrNull,
        )
    }
    val ids = assets.map { it.id }.toSet()
    val points = (json["trend"] as? JsonArray).orEmpty().mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val date = (item["date"] as? JsonPrimitive)?.contentOrNull?.take(ISO_DATE_LENGTH)
            ?.let(LocalDate::parse) ?: return@mapNotNull null
        PortfolioPoint(
            date = date,
            values = item.filterKeys { it in ids }
                .mapNotNull { (key, value) -> value.decimal()?.let { key to it } }.toMap(),
            total = item["_total"].decimal() ?: BigDecimal.ZERO,
        )
    }
    return PortfolioTrend(
        assets,
        points,
        Money(
            (json["total"].decimal() ?: BigDecimal.ZERO).setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            primary
        )
    )
}

private fun gain(value: BigDecimal?, cost: BigDecimal?): BigDecimal? =
    if (value != null && cost != null) (value - cost).money() else null

/** The form's fields; growth fields only for growth-rule holdings. */
private fun AssetEntity.withDraft(draft: AssetDraft): AssetEntity {
    val growth = draft.growth.takeIf { valuationMethod == ValuationMethod.GROWTH_RULE.wireName }
    return copy(
        name = draft.name.trim(),
        type = draft.type.wireName,
        currency = draft.currency.value,
        groupId = draft.groupId,
        purchaseDate = draft.purchaseDate?.toString(),
        purchasePrice = draft.purchasePrice?.money(),
        sellDate = draft.sellDate?.toString(),
        sellPrice = draft.sellPrice?.money(),
        growthType = growth?.type?.wireName,
        growthRate = growth?.rate,
        growthFrequency = growth?.frequency?.wireName,
        growthStartDate = growth?.startDate?.toString(),
        isArchived = draft.isArchived,
    )
}
