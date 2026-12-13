package com.usesecuro.feature.assets.data.remote

import com.usesecuro.feature.assets.repositoryapi.ArchivedHoldings
import com.usesecuro.feature.assets.repositoryapi.InvestedPoint
import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import kotlinx.datetime.LocalDate
import com.usesecuro.core.model.Money
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.core.network.filePart
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.isMissingRoute
import com.usesecuro.core.network.MissingRouteException
import com.usesecuro.core.network.newerRoute
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.DEFAULT_DOWNLOAD_LIMIT_BYTES
import com.usesecuro.core.network.bytesAtMost
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.assets.data.local.AssetEntity
import com.usesecuro.feature.assets.data.local.AssetGroupEntity
import com.usesecuro.feature.assets.data.local.AssetValueEntity
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** Talks to `/api/assets` and `/api/asset-groups` with the session token. */
class AssetsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetchAssets(): AssetsResult<List<AssetEntity>> =
        call { api -> api.list().map { it.toEntity() } }

    suspend fun fetchGroups(): AssetsResult<List<AssetGroupEntity>> =
        call { api -> api.groups().map { it.toEntity() } }

    suspend fun fetchValues(assetId: String): AssetsResult<List<AssetValueEntity>> =
        call { api -> api.values(assetId).map { it.toEntity() } }

    suspend fun createAsset(local: AssetEntity): AssetsResult<AssetEntity> = call { api ->
        val body = buildJsonObject {
            put("name", JsonPrimitive(local.name))
            put("type", JsonPrimitive(local.type))
            put("currency", JsonPrimitive(local.currency))
            put("valuation_method", JsonPrimitive(local.valuationMethod))
            putEditable(local)
            local.initialValue?.let { put("current_value", it.literal()) }
        }
        api.create(body).toEntity()
    }

    /** Market-priced holdings only send what the app edits for them: Securo derives the rest. */
    suspend fun updateAsset(local: AssetEntity): AssetsResult<AssetEntity> = call { api ->
        val body = buildJsonObject {
            put("name", JsonPrimitive(local.name))
            put("type", JsonPrimitive(local.type))
            put("group_id", local.groupId?.let(::JsonPrimitive) ?: JsonNull)
            put("is_archived", JsonPrimitive(local.isArchived))
            if (local.valuationMethod != MARKET_PRICE) {
                put("currency", JsonPrimitive(local.currency))
                putEditable(local)
            }
        }
        api.update(local.id, body, regenerateGrowth = local.regenerateGrowth).toEntity()
    }

    private fun JsonObjectBuilder.putEditable(local: AssetEntity) {
        put("group_id", local.groupId?.let(::JsonPrimitive) ?: JsonNull)
        put("is_archived", JsonPrimitive(local.isArchived))
        put("purchase_date", local.purchaseDate.orNull())
        put("purchase_price", local.purchasePrice?.literal() ?: JsonNull)
        put("sell_date", local.sellDate.orNull())
        put("sell_price", local.sellPrice?.literal() ?: JsonNull)
        put("growth_type", local.growthType.orNull())
        put("growth_rate", local.growthRate?.literal() ?: JsonNull)
        put("growth_frequency", local.growthFrequency.orNull())
        put("growth_start_date", local.growthStartDate.orNull())
    }

    suspend fun deleteAsset(id: String): AssetsResult<Unit> =
        call { api -> api.delete(id).orThrow() }

    suspend fun refreshPrice(id: String): AssetsResult<AssetEntity> =
        call { api -> api.refreshPrice(id).toEntity() }

    /** Securo 0.21; [AssetsError.UNSUPPORTED] from an older server. */
    suspend fun refreshAllPrices(): AssetsResult<AssetPriceRefreshResultDto> =
        call { api -> newerRoute { api.refreshAllPrices() } }

    suspend fun addValue(local: AssetValueEntity): AssetsResult<AssetValueEntity> = call { api ->
        api.addValue(local.assetId, AssetValueCreateDto(local.amount, local.date)).toEntity()
    }

    suspend fun deleteValue(id: String): AssetsResult<Unit> =
        call { api -> api.deleteValue(id).orThrow() }

    suspend fun createGroup(local: AssetGroupEntity): AssetsResult<AssetGroupEntity> = call { api ->
        api.createGroup(AssetGroupWriteDto(local.name, local.icon, local.color)).toEntity()
    }

    suspend fun updateGroup(local: AssetGroupEntity): AssetsResult<AssetGroupEntity> = call { api ->
        api.updateGroup(local.id, AssetGroupWriteDto(local.name, local.icon, local.color))
            .toEntity()
    }

    suspend fun deleteGroup(id: String): AssetsResult<Unit> =
        call { api -> api.deleteGroup(id).orThrow() }

    suspend fun orderGroups(ids: List<String>): AssetsResult<Unit> =
        call { api -> newerRoute { api.orderGroups(AssetGroupOrderDto(ids)).orThrow() } }

    // --- Market data and ledgers ---

    /** `null` from a server before 0.23 (no such route). */
    suspend fun performance(
        period: PerformancePeriod,
        benchmarks: List<Benchmark>,
        method: PerformanceMethod,
    ): AssetsResult<PortfolioPerformance?> = call { api ->
        try {
            // Time-weighted is the default: older servers then get the request they know.
            val wireMethod = method.wireName.takeIf { method != PerformanceMethod.TIME_WEIGHTED }
            api.performance(period.wireName, benchmarks.map { it.provider }, benchmarks.map { it.symbol }, wireMethod).toModel()
        } catch (exception: HttpException) {
            if (exception.isMissingRoute()) null else throw exception
        }
    }

    /** The server can turn comparison off (404): then there's nothing to find. */
    suspend fun searchBenchmarks(query: String): AssetsResult<List<Benchmark>> = call { api ->
        try {
            api.searchBenchmarks(query).map { it.toModel() }
        } catch (exception: HttpException) {
            if (exception.code() == HttpStatus.NOT_FOUND) emptyList() else throw exception
        }
    }

    suspend fun search(query: String): AssetsResult<List<MarketSymbolDto>> =
        call { api -> api.search(query) }

    suspend fun quote(symbol: String): AssetsResult<MarketQuoteDto> =
        call { api -> api.quote(symbol) }

    /** A market-priced holding: the ticker and quantity are enough; Securo seeds the opening buy. */
    suspend fun createMarketHolding(body: kotlinx.serialization.json.JsonObject): AssetsResult<AssetEntity> =
        call { api -> api.create(body).toEntity() }

    suspend fun valueTrend(id: String): AssetsResult<List<TrendPointDto>> =
        call { api -> api.valueTrend(id) }

    suspend fun trades(id: String): AssetsResult<List<AssetTradeDto>> =
        call { api -> api.trades(id) }

    suspend fun allTrades(kind: String?): AssetsResult<List<AssetTradeDto>> =
        call { api -> api.allTrades(kind) }

    suspend fun addTrade(assetId: String, body: TradeWriteDto): AssetsResult<AssetEntity> =
        call { api -> api.addTrade(assetId, body).toEntity() }

    suspend fun updateTrade(id: String, body: TradeWriteDto): AssetsResult<AssetEntity> =
        call { api -> api.updateTrade(id, body).toEntity() }

    suspend fun deleteTrade(id: String): AssetsResult<AssetEntity> =
        call { api -> api.deleteTrade(id).toEntity() }

    suspend fun buy(body: BuyDto): AssetsResult<AssetEntity> =
        call { api -> api.buy(body).toEntity() }

    suspend fun portfolioTrend(): AssetsResult<kotlinx.serialization.json.JsonObject> =
        call { api -> api.portfolioTrend() }

    suspend fun importPreview(
        file: ByteArray,
        fileName: String,
        columnMapping: String?,
        dateFormat: String?,
        groupId: String?,
    ): AssetsResult<ImportPreviewDto> = call { api ->
        val text = "text/plain".toMediaType()
        api.importPreview(
            file = filePart(file, fileName, "text/csv", fallbackName = "holdings.csv"),
            columnMapping = columnMapping?.toRequestBody(text),
            dateFormat = dateFormat?.toRequestBody(text),
            groupId = groupId?.toRequestBody(text),
        )
    }

    suspend fun importOrders(body: ImportRequestDto): AssetsResult<ImportResultDto> =
        call { api -> api.importOrders(body) }

    suspend fun importTemplate(): AssetsResult<ByteArray> =
        call { api -> api.importTemplate().use { it.bytesAtMost(DEFAULT_DOWNLOAD_LIMIT_BYTES) } }

    suspend fun importLogs(): AssetsResult<List<ImportLogDto>> = call { api -> api.importLogs() }

    suspend fun deleteImportLog(id: String): AssetsResult<Unit> =
        call { api -> api.deleteImportLog(id).orThrow() }

    /** `null` from a server before 0.24, which has no such route. */
    suspend fun portfolioInvested(): AssetsResult<List<InvestedPoint>?> = call { api ->
        try {
            api.portfolioInvested().map { InvestedPoint(LocalDate.parse(it.date.take(ISO_DATE_LENGTH)), it.amount) }.sortedBy { it.date }
        } catch (exception: HttpException) {
            if (exception.isMissingRoute()) null else throw exception
        }
    }

    /** `null` from a server before 0.24: `archived-count` lands on the holding route there and is refused. */
    suspend fun archivedHoldings(): AssetsResult<ArchivedHoldings?> = call { api ->
        try {
            api.archivedCount().let { ArchivedHoldings(it.count, it.byWallet, it.ungrouped) }
        } catch (exception: HttpException) {
            if (exception.isMissingRoute()) null else throw exception
        }
    }

    suspend fun orderAssets(ids: List<String>): AssetsResult<Unit> =
        call { api -> api.orderAssets(AssetOrderDto(ids)).orThrow() }

    private fun retrofit2.Response<Unit>.orThrow() {
        if (!isSuccessful) throw HttpException(this)
    }

    private suspend fun <T> call(block: suspend (AssetsApi) -> T): AssetsResult<T> =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext AssetsResult.Failure(AssetsError.OFFLINE)
            val api =
                clientFactory.retrofit(config, authenticated = true).create(AssetsApi::class.java)
            try {
                AssetsResult.Success(block(api))
            } catch (exception: HttpException) {
                exception.toFailure()
            } catch (_: MissingRouteException) {
                AssetsResult.Failure(AssetsError.UNSUPPORTED)
            } catch (_: SerializationException) {
                AssetsResult.Failure(AssetsError.SERVER_ERROR)
            } catch (exception: IOException) {
                AssetsResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> AssetsError.UNTRUSTED_CERTIFICATE
                        NetworkFailure.TOO_LARGE -> AssetsError.TOO_LARGE
                        else -> AssetsError.OFFLINE
                    },
                )
            }
        }

    private fun HttpException.toFailure(): AssetsResult.Failure {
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
            HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) AssetsError.READ_ONLY else AssetsError.REJECTED
            HttpStatus.NOT_FOUND -> AssetsError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> AssetsError.REJECTED
            HttpStatus.UNAUTHORIZED -> AssetsError.OFFLINE
            HttpStatus.PAYLOAD_TOO_LARGE -> AssetsError.TOO_LARGE
            HttpStatus.TOO_MANY_REQUESTS -> AssetsError.RATE_LIMITED
            else -> AssetsError.SERVER_ERROR
        }
        return AssetsResult.Failure(error, detail)
    }

    private companion object {
        const val MARKET_PRICE = "market_price"
    }
}

private fun BigDecimal.literal() = JsonUnquotedLiteral(toPlainString())

private fun String?.orNull() = this?.let(::JsonPrimitive) ?: JsonNull

private fun BigDecimal.money() = setScale(Money.SCALE, RoundingMode.HALF_EVEN)

private fun AssetDto.toEntity() = AssetEntity(
    id = id,
    name = name,
    type = type,
    currency = currency,
    valuationMethod = valuationMethod,
    units = units,
    groupId = groupId,
    currentValue = currentValue?.money(),
    currentValuePrimary = currentValuePrimary?.money(),
    gainLoss = gainLoss?.money(),
    purchaseDate = purchaseDate?.take(ISO_DATE_LENGTH),
    purchasePrice = purchasePrice?.money(),
    sellDate = sellDate?.take(ISO_DATE_LENGTH),
    sellPrice = sellPrice?.money(),
    growthType = growthType,
    growthRate = growthRate,
    growthFrequency = growthFrequency,
    growthStartDate = growthStartDate?.take(ISO_DATE_LENGTH),
    isArchived = isArchived,
    position = position,
    ticker = ticker,
    lastPrice = lastPrice,
    source = source,
    transactionCount = transactionCount,
    tickerExchange = tickerExchange,
    connectionId = connectionId,
    lastPriceAt = lastPriceAt,
    providerValueDate = providerValueDate,
    logoUrl = logoUrl,
    averagePrice = averagePrice,
    totalInvested = totalInvested?.money(),
    realizedGain = realizedGain?.money(),
    currentValueExact = currentValue,
    currentValuePrimaryExact = currentValuePrimary,
    syncState = SyncState.SYNCED,
)

private fun AssetValueDto.toEntity() = AssetValueEntity(
    id = id,
    assetId = assetId,
    amount = amount.money(),
    date = date.take(ISO_DATE_LENGTH),
    source = source,
    syncState = SyncState.SYNCED,
)

private fun AssetGroupDto.toEntity() = AssetGroupEntity(
    id = id,
    name = name,
    icon = icon,
    color = color,
    position = position,
    source = source,
    institutionName = institutionName,
    syncState = SyncState.SYNCED,
)
