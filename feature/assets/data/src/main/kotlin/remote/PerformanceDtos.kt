package com.usesecuro.feature.assets.data.remote

import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.feature.assets.repositoryapi.BenchmarkError
import com.usesecuro.feature.assets.repositoryapi.BenchmarkResult
import com.usesecuro.feature.assets.repositoryapi.PerformancePoint
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class PerformanceDto(
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("portfolio_return") val portfolioReturn: Double? = null,
    val benchmarks: List<BenchmarkPerformanceDto> = emptyList(),
    val points: List<PerformancePointDto> = emptyList(),
    /** Securo 0.24; absent before. */
    val method: String? = null,
)

@Serializable
internal data class BenchmarkPerformanceDto(
    val key: String,
    val symbol: String,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("benchmark_return") val benchmarkReturn: Double? = null,
    @SerialName("excess_return") val excessReturn: Double? = null,
    @SerialName("source_error") val sourceError: String? = null,
)

@Serializable
internal data class PerformancePointDto(val date: String, val portfolio: Double, val benchmarks: Map<String, Double> = emptyMap())

@Serializable
internal data class BenchmarkMatchDto(val symbol: String, val name: String, val exchange: String? = null, val provider: String)

internal fun PerformanceDto.toModel() = PortfolioPerformance(
    method = PerformanceMethod.fromWire(method),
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
        )
    },
    points = points.map { PerformancePoint(LocalDate.parse(it.date), it.portfolio, it.benchmarks) },
)

internal fun BenchmarkMatchDto.toModel() = Benchmark(provider, symbol, name, exchange)
