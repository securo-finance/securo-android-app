package com.usesecuro.feature.goals.ui.editor

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.goals.repositoryapi.GoalHistory
import com.usesecuro.feature.goals.repositoryapi.GoalHistoryNote
import com.usesecuro.feature.goals.repositoryapi.GoalsError
import com.usesecuro.feature.goals.repositoryapi.GoalsResult
import com.usesecuro.feature.goals.testing.FakeGoalsRepository
import com.usesecuro.feature.goals.testing.FakeGoalsRepository.Companion.goal
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class GoalChartTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate(2026, 11, 30)

    @Test
    fun historyUpToTodayThenAStraightLineToTheTarget() {
        val goal = goal(target = "2000", current = "500", targetDate = LocalDate(2026, 12, 28))
        val history = listOf(LocalDate(2026, 11, 2) to BigDecimal("100"), LocalDate(2026, 11, 16) to BigDecimal("300"))

        val chart = goalChart(goal, history, today)!!

        assertEquals(
            listOf(LocalDate(2026, 11, 2), LocalDate(2026, 11, 9), LocalDate(2026, 11, 16), LocalDate(2026, 11, 23), today,
                LocalDate(2026, 12, 7), LocalDate(2026, 12, 14), LocalDate(2026, 12, 21), LocalDate(2026, 12, 28)),
            chart.dates,
        )
        // Each week keeps the last amount known by then; today is the goal's current amount.
        assertEquals(listOf("100", "100", "300", "300", "500.00"), chart.actual.take(5).map { it!!.toPlainString() })
        assertTrue(chart.actual.drop(5).all { it == null })
        assertNull(chart.projected.first())
        assertEquals(0, chart.projected[4]!!.compareTo(BigDecimal("500")))
        assertEquals(0, chart.projected.last()!!.compareTo(BigDecimal("2000")))
        assertTrue(chart.projects)
    }

    @Test
    fun withoutATargetDateItShowsWhereTheGoalStands() {
        val goal = goal(current = "500", targetDate = null)

        val chart = goalChart(goal, listOf(LocalDate(2026, 10, 1) to BigDecimal("200")), today)!!

        assertFalse(chart.projects)
        assertEquals(0, chart.projected.last()!!.compareTo(BigDecimal("500")))
    }

    @Test
    fun nothingToDrawIsNoChart() {
        assertNull(goalChart(goal(targetDate = null), emptyList(), today))
    }

    @Test
    fun theEditorLoadsTheHistoryOfASavedGoal() = runTest {
        val repository = FakeGoalsRepository().apply {
            goals.value = listOf(goal(id = "g1"))
            histories["g1"] = GoalsResult.Success(GoalHistory(emptyList(), GoalHistoryNote.CURRENCY))
        }
        val viewModel = GoalEditorViewModel("g1", repository, FakeAccountsRepository(), FakeAuthRepository(), FakeAssetsRepository()) { today }
        advanceUntilIdle()

        assertEquals(GoalHistoryNote.CURRENCY, (viewModel.uiState.value.chart as GoalChartState.Loaded).note)
    }

    @Test
    fun offlineTheForecastStillShows() = runTest {
        val repository = FakeGoalsRepository().apply {
            goals.value = listOf(goal(id = "g1"))
            histories["g1"] = GoalsResult.Failure(GoalsError.OFFLINE)
        }
        val viewModel = GoalEditorViewModel("g1", repository, FakeAccountsRepository(), FakeAuthRepository(), FakeAssetsRepository()) { today }
        advanceUntilIdle()

        val failed = viewModel.uiState.value.chart as GoalChartState.Failed
        assertTrue(failed.data!!.projects)
    }
}
