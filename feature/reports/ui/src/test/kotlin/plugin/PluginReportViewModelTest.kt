package com.usesecuro.feature.reports.ui.plugin

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.reports.repositoryapi.PluginReport
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import com.usesecuro.feature.reports.repositoryapi.PluginReportPeriod
import com.usesecuro.feature.reports.repositoryapi.PluginReportResult
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.repositoryapi.ValueFormat
import com.usesecuro.feature.reports.testing.FakeReportsRepository
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** A fixed day: tests never depend on the real date. */
private val Today = LocalDate(2026, 9, 26)

class PluginReportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeReportsRepository()
    private val info = PluginReportInfo("acme/costs", "Costs", "fixed", "Fixed costs", null)
    private val report = PluginReport("USD", null, emptyList(), 0.0, emptyList())

    @Test
    fun loadsTheReportForSixMonthsFirstThenThePickedPeriod() {
        repository.pluginReports = listOf(info)
        repository.pluginResults["fixed"] = PluginReportResult.Success(report)

        val viewModel = PluginReportViewModel("acme/costs", "fixed", repository)
        // The first load used today's date; pick a period to load again with the fixed day.
        viewModel.today = { Today }
        viewModel.selectPeriod(PluginPeriod.LAST_MONTH)

        assertEquals(report, viewModel.uiState.value.report)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(PluginReportPeriod(LocalDate(2026, 8, 1), LocalDate(2026, 8, 31)), repository.pluginPeriods.last())
        assertEquals(2, repository.pluginPeriods.size)
    }

    @Test
    fun aFailureKeepsSecurosWords() {
        repository.pluginReports = listOf(info)
        repository.pluginResults["fixed"] = PluginReportResult.Failure(ReportsError.SERVER_ERROR, "The plugin failed.")

        val state = PluginReportViewModel("acme/costs", "fixed", repository).uiState.value

        assertNull(state.report)
        assertEquals(ReportsError.SERVER_ERROR, state.error)
        assertEquals("The plugin failed.", state.errorDetail)
    }

    @Test
    fun aReportNoLongerInstalledIsNotAvailable() {
        val state = PluginReportViewModel("acme/gone", "fixed", repository).uiState.value

        assertEquals(ReportsError.NOT_AVAILABLE, state.error)
        assertEquals(0, repository.pluginPeriods.size)
    }

    @Test
    fun periodsMatchTheReportsPresets() {
        assertEquals(LocalDate(2026, 9, 1), periodFor(PluginPeriod.THIS_MONTH, Today).from)
        assertEquals(LocalDate(2026, 4, 1), periodFor(PluginPeriod.MONTHS_6, Today).from)
        assertEquals(LocalDate(2026, 1, 1), periodFor(PluginPeriod.YEAR_TO_DATE, Today).from)
        assertEquals(LocalDate(2025, 10, 1), periodFor(PluginPeriod.YEAR_1, Today).from)
    }

    @Test
    fun valuesReadAsOnTheWeb() {
        val us = Locale.US
        assertEquals("12.5%", formatPluginValue(12.46, ValueFormat.PERCENT, "USD", us))
        assertEquals("1,234.57", formatPluginValue(1234.567, ValueFormat.NUMBER, "USD", us))
        assertEquals("$1,234.57", formatPluginValue(1234.567, ValueFormat.CURRENCY, "USD", us))
        assertEquals("1,234.5", formatPluginValue(1234.5, ValueFormat.CURRENCY, "???", us))
        assertEquals("abc", formatPluginCell("abc", ValueFormat.CURRENCY, "USD", us))
        assertEquals(listOf(1f, 0.5f, 0f), sharesOf(listOf(-10.0, 5.0, 0.0)))
        assertEquals("Nov 3, 2026", formatPluginCell("2026-11-03", ValueFormat.DATE, "USD", us))
        assertEquals("Jun 2026", formatAxisLabel("2026-06", "month", us))
        assertEquals("Q3", formatAxisLabel("Q3", "month", us))
    }
}
