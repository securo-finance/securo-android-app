package com.usesecuro.feature.assets.repositoryapi

import java.math.BigDecimal
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.minus

/** The Performance tab's periods (Securo 0.23 `GET /api/assets/performance`), [months] back from the end. */
enum class PerformancePeriod(val wireName: String, private val months: Int) {
    MONTHS_3("3m", 3),
    MONTHS_6("6m", 6),
    YEAR_TO_DATE("ytd", 0),
    YEAR_1("1y", 12),
    YEARS_3("3y", 36),
    YEARS_5("5y", 60),
    ;

    /**
     * The first day this period asks for, ending on [end], before the portfolio's own history cuts
     * it short: like Securo's `period_start`, months back, on the last day of a shorter month.
     */
    fun requestedStart(end: LocalDate): LocalDate =
        if (this == YEAR_TO_DATE) LocalDate(end.year, Month.JANUARY, 1) else end.minus(DatePeriod(months = months))

    companion object {
        fun fromWire(value: String?): PerformancePeriod? = entries.firstOrNull { it.wireName == value }
    }
}

/** An index, ETF, stock or crypto to compare the portfolio with. */
data class Benchmark(val provider: String, val symbol: String, val name: String, val exchange: String? = null) {
    /** How Securo names its series: `provider:symbol`. */
    val key: String get() = "$provider:$symbol"
}

/** How a return is measured (Securo 0.24): time-weighted, or money-weighted (IRR). */
enum class PerformanceMethod(val wireName: String) {
    /** Each period's change, net of contributions and withdrawals, compounded. */
    TIME_WEIGHTED("twr"),

    /** The single rate at which what was held, plus what went in and less what came out, grows into what it's worth. */
    MONEY_WEIGHTED("mwr"),
    ;

    companion object {
        fun fromWire(value: String?): PerformanceMethod? = entries.firstOrNull { it.wireName == value }
    }
}

/**
 * The portfolio's gross return over the period, and each benchmark's; [points] are percentages
 * from the start (0), the benchmarks' from their own start.
 */
data class PortfolioPerformance(
    val start: LocalDate,
    val end: LocalDate,
    /** `null` without enough history for the period. */
    val portfolioReturn: Double?,
    val benchmarks: List<BenchmarkResult>,
    val points: List<PerformancePoint>,
    /** How it was measured; `null` from a server before 0.24, which measures time-weighted only. */
    val method: PerformanceMethod? = null,
    /** Securo 0.24, time-weighted only: the portfolio's risk statistics over the period. */
    val risk: PerformanceRisk? = null,
    /** The period Securo measured; `null` when it sent one this app doesn't know. */
    val period: PerformancePeriod? = null,
)

/**
 * Risk statistics of one series over the period (Securo 0.24). Returns, volatility and drawdowns
 * are fractions (0.12 is 12%), not percentages like the returns above; the ratios are plain numbers.
 * Any of them is `null` without enough returns (Sharpe, Sortino and Calmar need 60).
 */
data class PerformanceRisk(
    /** The first day observed: the period can start later, where valuations begin. */
    val start: LocalDate,
    /** How many returns they're computed from. */
    val observations: Int,
    val annualizedReturn: Double? = null,
    val annualizedVolatility: Double? = null,
    /** The deepest fall from a running peak, negative. */
    val maxDrawdown: Double? = null,
    val sharpe: Double? = null,
    val sortino: Double? = null,
    val calmar: Double? = null,
)

/** Net money put into the holdings as of [date] (Securo 0.24): buys and fees less what sales brought in. */
data class InvestedPoint(val date: LocalDate, val amount: BigDecimal)

/** Archived holdings (Securo 0.24), so "Show archived" shows only when there are any. */
data class ArchivedHoldings(val count: Int, val byWallet: Map<String, Int>, val ungrouped: Int)

data class BenchmarkResult(
    val key: String,
    val symbol: String,
    /** When it starts later than the portfolio: its history begins then. */
    val start: LocalDate?,
    val benchmarkReturn: Double?,
    /** The portfolio's return minus this one's, in percentage points. */
    val excessReturn: Double?,
    val error: BenchmarkError?,
    /** Securo 0.24, time-weighted only. */
    val risk: PerformanceRisk? = null,
)

enum class BenchmarkError { UNAVAILABLE, RATE_LIMITED, NO_DATA, NO_FX_RATE }

data class PerformancePoint(val date: LocalDate, val portfolio: Double, val benchmarks: Map<String, Double>)
