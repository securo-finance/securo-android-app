package com.usesecuro.feature.reports.repositoryapi

import com.usesecuro.core.model.CurrencyCode
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

enum class ReportType(val path: String) {
    NET_WORTH("net-worth"),
    INCOME_EXPENSES("income-expenses"),
    CASH_FLOW("cash-flow"),
}

enum class ReportInterval(val wireName: String) {
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    YEARLY("yearly"),
}

/** Which period a report covers (the web's range presets). */
sealed interface ReportRange {
    /** The last [count] months; for cash flow, [count] months ahead. */
    data class Months(val count: Int) : ReportRange

    /** The last [count] days, today included (sent to Securo as a date range). */
    data class Days(val count: Int) : ReportRange

    /** From January 1 (the server applies the workspace's fiscal year). */
    data object YearToDate : ReportRange

    /** Up to 10 years, ending no later than today. */
    data class Custom(val from: LocalDate, val to: LocalDate) : ReportRange
}

data class ReportQuery(
    val type: ReportType,
    val range: ReportRange,
    val interval: ReportInterval = ReportInterval.MONTHLY,
    /** Cash flow only: estimate future flows from the history average. */
    val includeEstimate: Boolean = false,
    /** Only these accounts (Securo's `account_ids`); empty for every account. */
    val accountIds: Set<String> = emptySet(),
    /**
     * Net worth only: the assets of these wallets (Securo's `asset_group_ids`, a collection's
     * wallets). Once accounts or wallets are set, Securo leaves out every asset outside them.
     */
    val walletIds: Set<String> = emptySet(),
)

/**
 * A Securo collection (`/api/collections`, Securo 0.16): a named set of accounts and asset
 * wallets the web uses to narrow its dashboard, reports and transactions. An account can be in
 * several.
 */
data class AccountCollection(
    val id: String,
    val name: String,
    /** `#RRGGBB`. */
    val color: String,
    val accountIds: Set<String>,
    val walletIds: Set<String>,
)

/** A labelled amount with its color, e.g. "Assets" or a category. */
data class ReportItem(
    val key: String,
    val label: String,
    val value: BigDecimal,
    /** `#RRGGBB`. */
    val color: String,
    /** `accounts`, `assets`, `liabilities`, `income`, `expenses`, `investments`… */
    val group: String? = null,
)

/**
 * One point of the trend. [label] is the server's bucket: `2026-09-26` (daily), `2026-W39`
 * (weekly), `2026-09` (monthly) or `2026` (yearly).
 */
data class ReportPoint(
    val label: String,
    /** Net worth, net income or balance. */
    val value: BigDecimal,
    /** e.g. `accounts`/`assets`/`liabilities`, `income`/`expenses`, `inflow`/`outflow`. */
    val breakdowns: Map<String, BigDecimal>,
)

/** A report as Securo computes it; amounts are in the primary [currency]. */
data class Report(
    val query: ReportQuery,
    val currency: CurrencyCode,
    val primaryValue: BigDecimal,
    val changeAmount: BigDecimal,
    /** Percent (12.5 = +12.5%); `null` when the start was zero. */
    val changePercent: Double?,
    val breakdowns: List<ReportItem>,
    val points: List<ReportPoint>,
    /** Per account/asset (net worth) or per category (income vs expenses, cash flow). */
    val composition: List<ReportItem>,
    /** Cash flow: the label from which points are forecasts (today). */
    val forecastStartLabel: String?,
    val fetchedAtEpochMillis: Long,
    /**
     * Income vs expenses only: the largest categories of each group (`expenses`, `income`), largest
     * first, with "Other" (`other`) last; one value per [points] entry, all positive.
     */
    val categoryTrends: List<CategoryTrend> = emptyList(),
    /** Cash flow only, from Securo 0.16.4: the projection's lowest point; `null` from older servers. */
    val runway: CashFlowRunway? = null,
)

/**
 * The cash flow projection's lowest balance ([lowestBalance] on [lowestOn], from today to the end
 * of the range) and, when the balance goes below zero, the first day it does ([runsOutOn]).
 */
data class CashFlowRunway(
    val lowestBalance: BigDecimal,
    val lowestOn: LocalDate,
    val runsOutOn: LocalDate?,
)

/** One category's amount per period, for the category trends sparklines. */
data class CategoryTrend(
    val key: String,
    val label: String,
    /** `#RRGGBB`. */
    val color: String,
    val total: BigDecimal,
    /** `expenses` or `income`. */
    val group: String?,
    val values: List<BigDecimal>,
)

enum class ReportsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,

    /** The server refused the range (e.g. too long, in the future). */
    INVALID_RANGE,
    SERVER_ERROR,

    /** The server doesn't have this report (an older Securo answers 404). */
    NOT_AVAILABLE,
}

/**
 * Bridge to the reports feature. Reports are computed by Securo (spec rule 1); the last copy of
 * each report is kept on the device, so a report opens at once and works offline.
 */
interface ReportsRepository {
    /** The saved copy of [query], or `null` if it was never downloaded. */
    fun observe(query: ReportQuery): Flow<Report?>

    /** Downloads [query]; `null` on success. */
    suspend fun refresh(query: ReportQuery): ReportsError?

    /**
     * The workspace's collections, read online and not kept; `null` when they couldn't be read
     * (offline, server error). A server without collections answers an empty list.
     */
    suspend fun collections(): List<AccountCollection>?

    /**
     * Securo 0.19's income & expense statement: net amounts per category group for [month] and the
     * [months] − 1 before it, read online (nothing is kept on the device).
     */
    suspend fun categoryStatement(month: LocalDate, months: Int): StatementResult

    /**
     * Securo 0.21: the reports installed plugins add, named in [language] (online, not kept);
     * empty when plugins are off, older servers, or offline.
     */
    suspend fun pluginReports(language: String): List<PluginReportInfo>

    /** One plugin report over [period], read online. */
    suspend fun pluginReport(info: PluginReportInfo, period: PluginReportPeriod): PluginReportResult
}

/** The income & expense statement; [months] newest first, every list of values follows them. */
data class CategoryStatement(
    val currency: CurrencyCode,
    val months: List<LocalDate>,
    val income: StatementSection,
    val expenses: StatementSection,
)

data class StatementSection(val totals: List<BigDecimal>, val rows: List<StatementRow>)

/**
 * A group with its categories as [children], a category, or the uncategorized line ([label] `null`).
 * Values are signed: income positive, expenses negative.
 */
data class StatementRow(
    val key: String,
    val label: String?,
    val color: String?,
    val icon: String?,
    val values: List<BigDecimal>,
    val children: List<StatementRow> = emptyList(),
)

sealed interface StatementResult {
    data class Success(val statement: CategoryStatement) : StatementResult

    data class Failure(val error: ReportsError) : StatementResult
}
