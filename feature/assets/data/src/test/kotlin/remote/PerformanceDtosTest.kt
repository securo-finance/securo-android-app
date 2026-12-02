package com.usesecuro.feature.assets.data.remote

import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.feature.assets.repositoryapi.BenchmarkError
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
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
}
