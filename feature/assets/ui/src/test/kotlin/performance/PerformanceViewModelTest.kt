package com.usesecuro.feature.assets.ui.performance

import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PerformanceViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val spy = Benchmark("yahoo", "SPY", "S&P 500 ETF")
    private val selection = BenchmarkSelection()
    private val repository = FakeAssetsRepository().apply {
        nextPerformance = AssetsResult.Success(PortfolioPerformance(LocalDate(2025, 11, 30), LocalDate(2026, 11, 30), 12.5, emptyList(), emptyList()))
        benchmarkMatches = listOf(spy, Benchmark("yahoo", "GLD", "Gold"))
    }

    @Test
    fun aYearAtFirstThenThePeriodChosen() = runTest {
        val viewModel = PerformanceViewModel(repository, selection)
        advanceUntilIdle()
        viewModel.selectPeriod(PerformancePeriod.YEARS_3)
        advanceUntilIdle()

        assertEquals(listOf(PerformancePeriod.YEAR_1, PerformancePeriod.YEARS_3), repository.performanceRequests.map { it.first })
        assertEquals(12.5, viewModel.uiState.value.result!!.portfolioReturn!!, 0.0)
    }

    @Test
    fun whatTheCompareScreenPicksIsComparedOnceAndAtMostFive() = runTest {
        val viewModel = PerformanceViewModel(repository, selection)
        val search = BenchmarkSearchViewModel(repository, selection)
        search.pick(spy)
        search.pick(spy.copy(symbol = "spy"))
        (1..5).forEach { search.pick(Benchmark("yahoo", "B$it", "B$it")) }
        advanceUntilIdle()

        assertEquals(5, viewModel.uiState.value.benchmarks.size)
        assertFalse(viewModel.uiState.value.canAddBenchmark)
        assertEquals(spy, repository.performanceRequests.last().second.first())

        viewModel.removeBenchmark(spy.key)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canAddBenchmark)
    }

    @Test
    fun searchWaitsForTwoCharacters() = runTest {
        val search = BenchmarkSearchViewModel(repository, selection)
        search.onQueryChange("s")
        advanceUntilIdle()
        assertTrue(search.uiState.value.matches.isEmpty())

        search.onQueryChange("sp")
        advanceUntilIdle()
        assertEquals(listOf(spy), search.uiState.value.matches)
    }

    @Test
    fun anOlderServerHasNoTab() = runTest {
        repository.nextPerformance = AssetsResult.Success(null)
        val viewModel = PerformanceViewModel(repository, selection)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.unsupported)
    }

    @Test
    fun offlineSaysSo() = runTest {
        repository.nextPerformance = AssetsResult.Failure(AssetsError.OFFLINE)
        val viewModel = PerformanceViewModel(repository, selection)
        advanceUntilIdle()
        assertEquals(AssetsError.OFFLINE, viewModel.uiState.value.error)
    }

    @Test
    fun securo024OffersTheMoneyWeightedReturn() = runTest {
        repository.nextPerformance = AssetsResult.Success(
            PortfolioPerformance(LocalDate(2025, 11, 30), LocalDate(2026, 11, 30), 12.5, emptyList(), emptyList(), PerformanceMethod.TIME_WEIGHTED),
        )
        val viewModel = PerformanceViewModel(repository, selection)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.methodsSupported)

        viewModel.selectMethod(PerformanceMethod.MONEY_WEIGHTED)
        advanceUntilIdle()

        assertEquals(PerformanceMethod.MONEY_WEIGHTED, repository.performanceMethods.last())
        assertEquals(PerformanceMethod.MONEY_WEIGHTED, viewModel.uiState.value.method)
    }

    @Test
    fun anOlderServerOffersNoMethod() = runTest {
        val viewModel = PerformanceViewModel(repository, selection)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.methodsSupported)
    }
}

class WeeklyPointsTest {
    @Test
    fun oneAWeekWithTheLatestValueAndBenchmarksFromTheirStart() {
        val points = listOf(
            com.usesecuro.feature.assets.repositoryapi.PerformancePoint(LocalDate(2026, 1, 1), 0.0, emptyMap()),
            com.usesecuro.feature.assets.repositoryapi.PerformancePoint(LocalDate(2026, 1, 2), 1.0, emptyMap()),
            com.usesecuro.feature.assets.repositoryapi.PerformancePoint(LocalDate(2026, 1, 10), 2.0, mapOf("yahoo:SPY" to 0.0)),
            com.usesecuro.feature.assets.repositoryapi.PerformancePoint(LocalDate(2026, 1, 20), 3.0, mapOf("yahoo:SPY" to 1.5)),
        )

        val weeks = weekly(points)

        assertEquals(listOf(LocalDate(2026, 1, 1), LocalDate(2026, 1, 8), LocalDate(2026, 1, 15), LocalDate(2026, 1, 20)), weeks.map { it.date })
        assertEquals(listOf(0.0, 1.0, 2.0, 3.0), weeks.map { it.portfolio })
        assertEquals(listOf(null, null, 0.0, 1.5), weeks.map { it.benchmarks["yahoo:SPY"] })
    }
}
