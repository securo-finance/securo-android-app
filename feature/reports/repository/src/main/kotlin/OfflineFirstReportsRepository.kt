package com.usesecuro.feature.reports.repository

import com.usesecuro.feature.reports.repositoryapi.PluginReportResult
import com.usesecuro.feature.reports.repositoryapi.PluginReportPeriod
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import com.usesecuro.feature.reports.repositoryapi.StatementResult
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.reports.data.local.ReportCacheDao
import com.usesecuro.feature.reports.data.local.ReportCacheEntity
import com.usesecuro.feature.reports.data.remote.ItemDto
import com.usesecuro.feature.reports.data.remote.ReportDto
import com.usesecuro.feature.reports.data.remote.ReportFetch
import com.usesecuro.feature.reports.data.remote.ReportsRemoteDataSource
import com.usesecuro.feature.reports.data.remote.filterParams
import com.usesecuro.feature.reports.data.remote.toParams
import com.usesecuro.feature.reports.data.remote.MetaDto
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import com.usesecuro.feature.reports.repositoryapi.CashFlowRunway
import com.usesecuro.feature.reports.repositoryapi.CategoryTrend
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.Report
import com.usesecuro.feature.reports.repositoryapi.ReportItem
import com.usesecuro.feature.reports.repositoryapi.ReportPoint
import com.usesecuro.feature.reports.repositoryapi.ReportQuery
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.repositoryapi.ReportsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Epoch millis; injectable for tests. */
fun interface ReportsClock {
    fun nowMillis(): Long
}

/** Server-computed reports, the last copy of each query kept on the device. */
@Singleton
internal class OfflineFirstReportsRepository @Inject constructor(
    private val dao: ReportCacheDao,
    private val remote: ReportsRemoteDataSource,
    private val clock: ReportsClock,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : ReportsRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observe(query: ReportQuery): Flow<Report?> =
        dao.observe(query.cacheKey()).map { entry ->
            entry?.let {
                try {
                    json.decodeFromString(ReportDto.serializer(), it.json)
                        .toModel(query, it.fetchedAtEpochMillis)
                } catch (_: SerializationException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }

    override suspend fun refresh(query: ReportQuery): ReportsError? = activity.track {
        when (val result = remote.fetch(query)) {
            is ReportFetch.Failure -> result.error
            is ReportFetch.Success -> {
                dao.upsert(
                    ReportCacheEntity(
                        query.cacheKey(),
                        json.encodeToString(ReportDto.serializer(), result.report),
                        clock.nowMillis()
                    )
                )
                dao.trim(keep = CACHED_REPORTS)
                null
            }
        }
    }

    // Online and in memory: Securo works it out from the transactions each time, and nothing is written on the device.
    override suspend fun categoryStatement(month: LocalDate, months: Int): StatementResult =
        remote.categoryStatement(month, months)

    override suspend fun pluginReports(language: String): List<PluginReportInfo> = remote.pluginReports(language)

    override suspend fun pluginReport(info: PluginReportInfo, period: PluginReportPeriod): PluginReportResult =
        remote.pluginReport(info, period)

    override suspend fun collections(): List<AccountCollection>? = remote.collections()?.map {
        AccountCollection(it.id, it.name, it.color, it.accountIds.toSet(), it.walletIds.toSet())
    }

    private companion object {
        const val CACHED_REPORTS = 30
    }
}

/** Stable across launches: the report type plus its query parameters (the account filter's too), sorted. */
internal fun ReportQuery.cacheKey(): String {
    val lists = filterParams().flatMap { (key, values) -> values.map { key to it } }
    // "The last 30 days" keeps one saved copy, not one per day its dates were sent for.
    val days = (range as? ReportRange.Days)?.let { mapOf("days" to it.count.toString()) }
    val sent = toParams().let { params ->
        if (days == null) params else params - setOf(
            "start_date",
            "end_date"
        ) + days
    }
    val params = sent.toSortedMap().map { it.key to it.value } + lists
    return type.path + "?" + params.joinToString("&") { (key, value) -> "$key=$value" }
}

private fun ReportDto.toModel(query: ReportQuery, fetchedAt: Long) = Report(
    query = query,
    currency = CurrencyCode(meta.currency),
    primaryValue = summary.primaryValue,
    changeAmount = summary.changeAmount,
    changePercent = summary.changePercent,
    breakdowns = summary.breakdowns.map { it.toModel() },
    points = trend.map { ReportPoint(it.date, it.value, it.breakdowns) },
    composition = composition.map { it.toModel() },
    forecastStartLabel = meta.forecastStartDate,
    fetchedAtEpochMillis = fetchedAt,
    categoryTrends = categoryTrend.orEmpty().map { trend ->
        CategoryTrend(
            trend.key,
            trend.label,
            trend.color,
            trend.total,
            trend.group,
            trend.series.map { it.value })
    },
    runway = meta.runway(),
)

/** Only when the server sends the lowest point (Securo 0.16.4+) with a readable date. */
private fun MetaDto.runway(): CashFlowRunway? {
    val balance = lowestBalance ?: return null
    val lowestOn = lowestBalanceDate?.toLocalDateOrNull() ?: return null
    return CashFlowRunway(balance, lowestOn, runwayDate?.toLocalDateOrNull())
}

private fun String.toLocalDateOrNull(): LocalDate? = try {
    LocalDate.parse(this)
} catch (_: IllegalArgumentException) {
    null
}

private fun ItemDto.toModel() = ReportItem(key, label, value, color, group)
