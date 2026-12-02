package com.usesecuro.feature.assets.data.remote

import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.feature.assets.repositoryapi.BenchmarkError
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerformanceDtosTest {
    @Test
    fun readsSecurosPerformance() {
        val dto = Json { ignoreUnknownKeys = true }.decodeFromString(
            PerformanceDto.serializer(),
            """{"benchmark_symbol":"SPY","period":"1y","start_date":"2025-11-30","end_date":"2026-11-30","portfolio_return":12.5,
               "benchmarks":[{"key":"yahoo:SPY","symbol":"SPY","provider":"yahoo","start_date":"2025-12-01","benchmark_return":10.0,"excess_return":2.5},
                             {"key":"b3:IBOV","symbol":"IBOV","provider":"b3","source_error":"rate_limited"}],
               "points":[{"date":"2025-11-30","portfolio":0.0,"benchmarks":{}},{"date":"2026-11-30","portfolio":12.5,"benchmarks":{"yahoo:SPY":10.0}}]}""",
        )

        val performance = dto.toModel()

        assertEquals(LocalDate(2025, 11, 30), performance.start)
        assertEquals(2.5, performance.benchmarks.first().excessReturn!!, 0.0)
        assertEquals(BenchmarkError.RATE_LIMITED, performance.benchmarks[1].error)
        assertEquals(mapOf("yahoo:SPY" to 10.0), performance.points.last().benchmarks)
    }

    @Test
    fun readsTheMethodSecuro024Sends() {
        val json = Json { ignoreUnknownKeys = true }
        fun read(extra: String) = json.decodeFromString(
            PerformanceDto.serializer(),
            """{"period":"1y","start_date":"2025-11-30","end_date":"2026-11-30"$extra}""",
        ).toModel()

        assertEquals(PerformanceMethod.MONEY_WEIGHTED, read(""","method":"mwr"""").method)
        assertEquals(null, read("").method)
    }

    @Test
    fun readsTheRiskStatisticsSecuro024Sends() {
        val dto = Json { ignoreUnknownKeys = true }.decodeFromString(
            PerformanceDto.serializer(),
            """{"period":"1y","start_date":"2025-11-30","end_date":"2026-11-30","method":"twr",
               "risk":{"start_date":"2025-12-14","observations":4,"annualized_return":0.328959,"annualized_volatility":0.33971,
                       "max_drawdown":-0.006402,"current_drawdown":-0.006402,"sharpe":null,"sortino":null,"calmar":null},
               "benchmarks":[{"key":"yahoo:SPY","symbol":"SPY","provider":"yahoo",
                              "risk":{"start_date":"2025-12-01","observations":250,"sharpe":1.25}}]}""",
        )

        val performance = dto.toModel()

        val risk = performance.risk!!
        assertEquals(LocalDate(2025, 12, 14), risk.start)
        assertEquals(4, risk.observations)
        assertEquals(-0.006402, risk.maxDrawdown!!, 0.0)
        assertNull(risk.sharpe)
        assertEquals(1.25, performance.benchmarks.single().risk!!.sharpe!!, 0.0)
    }

    @Test
    fun anOlderServerSendsNoRisk() {
        val dto = Json { ignoreUnknownKeys = true }.decodeFromString(
            PerformanceDto.serializer(),
            """{"period":"1y","start_date":"2025-11-30","end_date":"2026-11-30","benchmarks":[{"key":"yahoo:SPY","symbol":"SPY"}]}""",
        )

        assertNull(dto.toModel().risk)
        assertNull(dto.toModel().benchmarks.single().risk)
    }

    @Test
    fun readsThePeriodSecuroMeasured() {
        val json = Json { ignoreUnknownKeys = true }
        fun read(period: String) = json.decodeFromString(
            PerformanceDto.serializer(),
            """{"period":"$period","start_date":"2025-11-30","end_date":"2026-11-30"}""",
        ).toModel()

        assertEquals(PerformancePeriod.YEARS_3, read("3y").period)
        assertNull(read("10y").period)
    }

    @Test
    fun theRequestedStartIsMonthsBackLikeSecuros() {
        val end = LocalDate(2026, 5, 31)

        assertEquals(LocalDate(2026, 2, 28), PerformancePeriod.MONTHS_3.requestedStart(end))
        assertEquals(LocalDate(2025, 5, 31), PerformancePeriod.YEAR_1.requestedStart(end))
        assertEquals(LocalDate(2021, 5, 31), PerformancePeriod.YEARS_5.requestedStart(end))
        assertEquals(LocalDate(2026, 1, 1), PerformancePeriod.YEAR_TO_DATE.requestedStart(end))
    }
}
