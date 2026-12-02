package com.usesecuro.feature.assets.data.remote

import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.feature.assets.repositoryapi.BenchmarkError
import com.usesecuro.feature.assets.repositoryapi.BenchmarkResult
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.repositoryapi.PerformancePoint
import com.usesecuro.feature.assets.repositoryapi.PerformanceRisk
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class PerformanceDto(
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    val period: String? = null,
    @SerialName("portfolio_return") val portfolioReturn: Double? = null,
    val benchmarks: List<BenchmarkPerformanceDto> = emptyList(),
    val points: List<PerformancePointDto> = emptyList(),
    /** Securo 0.24; absent before. */
    val method: String? = null,
    /** Securo 0.24, time-weighted only. */
    val risk: RiskDto? = null,
)

@Serializable
internal data class RiskDto(
    @SerialName("start_date") val startDate: String,
    val observations: Int,
    @SerialName("annualized_return") val annualizedReturn: Double? = null,
    @SerialName("annualized_volatility") val annualizedVolatility: Double? = null,
    @SerialName("max_drawdown") val maxDrawdown: Double? = null,
    val sharpe: Double? = null,
    val sortino: Double? = null,
    val calmar: Double? = null,
)

@Serializable
internal data class BenchmarkPerformanceDto(
    val key: String,
    val symbol: String,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("benchmark_return") val benchmarkReturn: Double? = null,
    @SerialName("excess_return") val excessReturn: Double? = null,
    @SerialName("source_error") val sourceError: String? = null,
    val risk: RiskDto? = null,
)

@Serializable
internal data class PerformancePointDto(val date: String, val portfolio: Double, val benchmarks: Map<String, Double> = emptyMap())

@Serializable
internal data class BenchmarkMatchDto(val symbol: String, val name: String, val exchange: String? = null, val provider: String)

internal fun PerformanceDto.toModel() = PortfolioPerformance(
    method = PerformanceMethod.fromWire(method),
    risk = risk?.toModel(),
    period = PerformancePeriod.fromWire(period),
    start = LocalDate.parse(startDate),
    end = LocalDate.parse(endDate),
    portfolioReturn = portfolioReturn,
    benchmarks = benchmarks.map {
        BenchmarkResult(
            key = it.key,
            symbol = it.symbol,
            start = it.startDate?.let(LocalDate::parse),
            benchmarkReturn = it.benchmarkReturn,
            excessReturn = it.excessReturn,
            error = when (it.sourceError) {
                null -> null
                "rate_limited" -> BenchmarkError.RATE_LIMITED
                "no_data" -> BenchmarkError.NO_DATA
                "no_fx_rate" -> BenchmarkError.NO_FX_RATE
                else -> BenchmarkError.UNAVAILABLE
            },
            risk = it.risk?.toModel(),
        )
    },
    points = points.map { PerformancePoint(LocalDate.parse(it.date), it.portfolio, it.benchmarks) },
)

internal fun RiskDto.toModel() = PerformanceRisk(
    start = LocalDate.parse(startDate),
    observations = observations,
    annualizedReturn = annualizedReturn,
    annualizedVolatility = annualizedVolatility,
    maxDrawdown = maxDrawdown,
    sharpe = sharpe,
    sortino = sortino,
    calmar = calmar,
)

internal fun BenchmarkMatchDto.toModel() = Benchmark(provider, symbol, name, exchange)
