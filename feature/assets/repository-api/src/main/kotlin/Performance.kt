package com.usesecuro.feature.assets.repositoryapi

import kotlinx.datetime.LocalDate

/** The Performance tab's periods (Securo 0.23 `GET /api/assets/performance`). */
enum class PerformancePeriod(val wireName: String) {
    MONTHS_3("3m"),
    MONTHS_6("6m"),
    YEAR_TO_DATE("ytd"),
    YEAR_1("1y"),
    YEARS_3("3y"),
    YEARS_5("5y"),
}

/** An index, ETF, stock or crypto to compare the portfolio with. */
data class Benchmark(val provider: String, val symbol: String, val name: String, val exchange: String? = null) {
    /** How Securo names its series: `provider:symbol`. */
    val key: String get() = "$provider:$symbol"
}

/**
 * The portfolio's time-weighted gross return over the period, and each benchmark's; [points] are
 * percentages from the start (0), the benchmarks' from their own start.
 */
data class PortfolioPerformance(
    val start: LocalDate,
    val end: LocalDate,
    /** `null` without enough history for the period. */
    val portfolioReturn: Double?,
    val benchmarks: List<BenchmarkResult>,
    val points: List<PerformancePoint>,
)

data class BenchmarkResult(
    val key: String,
    val symbol: String,
    /** When it starts later than the portfolio: its history begins then. */
    val start: LocalDate?,
    val benchmarkReturn: Double?,
    /** The portfolio's return minus this one's, in percentage points. */
    val excessReturn: Double?,
    val error: BenchmarkError?,
)

enum class BenchmarkError { UNAVAILABLE, RATE_LIMITED, NO_DATA, NO_FX_RATE }

data class PerformancePoint(val date: LocalDate, val portfolio: Double, val benchmarks: Map<String, Double>)
