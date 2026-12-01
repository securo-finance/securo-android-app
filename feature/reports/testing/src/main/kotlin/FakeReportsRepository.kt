package com.usesecuro.feature.reports.testing

import com.usesecuro.feature.reports.repositoryapi.PluginReportResult
import com.usesecuro.feature.reports.repositoryapi.PluginReportPeriod
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import kotlinx.datetime.LocalDate
import com.usesecuro.feature.reports.repositoryapi.StatementResult
import kotlinx.coroutines.CompletableDeferred
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import com.usesecuro.feature.reports.repositoryapi.Report
import com.usesecuro.feature.reports.repositoryapi.ReportQuery
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.repositoryapi.ReportsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Test double for [ReportsRepository]: tests put reports in [reports] and inspect [refreshed]. */
class FakeReportsRepository : ReportsRepository {
    val reports = MutableStateFlow<Map<ReportQuery, Report>>(emptyMap())
    val refreshed = mutableListOf<ReportQuery>()
    var nextError: ReportsError? = null

    /** Reports the server would answer with, keyed by query. */
    var serverReports: Map<ReportQuery, Report> = emptyMap()

    override fun observe(query: ReportQuery): Flow<Report?> = reports.map { it[query] }

    /** What [collections] answers; `null` as if offline. */
    var serverCollections: List<AccountCollection>? = emptyList()

    override suspend fun collections(): List<AccountCollection>? = serverCollections

    var statementResult: StatementResult = StatementResult.Failure(ReportsError.OFFLINE)
    val statementMonths = mutableListOf<LocalDate>()

    override suspend fun categoryStatement(month: LocalDate, months: Int): StatementResult {
        statementMonths += month
        return statementResult
    }

    /** While set, downloads wait for it: a slow server. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun refresh(query: ReportQuery): ReportsError? {
        refreshed += query
        gate?.await()
        val error = nextError
        if (error == null) serverReports[query]?.let {
            reports.value = reports.value + (query to it)
        }
        return error
    }

    /** The installed plugins' reports, and each one's answer by key. */
    var pluginReports: List<PluginReportInfo> = emptyList()
    val pluginResults = mutableMapOf<String, PluginReportResult>()
    val pluginPeriods = mutableListOf<PluginReportPeriod>()

    override suspend fun pluginReports(language: String): List<PluginReportInfo> = pluginReports

    override suspend fun pluginReport(info: PluginReportInfo, period: PluginReportPeriod): PluginReportResult {
        pluginPeriods += period
        return pluginResults[info.key] ?: PluginReportResult.Failure(ReportsError.NOT_AVAILABLE)
    }
}
