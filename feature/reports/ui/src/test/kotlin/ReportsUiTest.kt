@file:OptIn(ExperimentalCoroutinesApi::class)

package com.usesecuro.feature.reports.ui

import com.usesecuro.feature.reports.ui.statement.changeOf
import com.usesecuro.feature.reports.ui.statement.CategoryStatementViewModel
import com.usesecuro.feature.reports.testing.FakeReportChoicesRepository
import com.usesecuro.core.model.SavedReportCollection
import com.usesecuro.core.model.SavedReportSelection
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import org.junit.Assert.assertNull
import com.usesecuro.core.model.Money
import com.usesecuro.feature.reports.repositoryapi.CashFlowRunway
import org.junit.Assert.assertFalse
import kotlinx.coroutines.CompletableDeferred
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.reports.repositoryapi.CategoryTrend
import com.usesecuro.feature.reports.repositoryapi.Report
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.repositoryapi.ReportItem
import com.usesecuro.feature.reports.repositoryapi.ReportPoint
import com.usesecuro.feature.reports.repositoryapi.ReportQuery
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.ReportType
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.testing.FakeReportsRepository
import java.math.BigDecimal
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A fixed day: tests never depend on the real date. */
private val Today = LocalDate(2026, 9, 26)

class ReportsUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeReportsRepository()
    private val choices = FakeReportChoicesRepository()
    private val accounts = FakeAccountsRepository()

    private fun report(
        query: ReportQuery,
        points: List<ReportPoint> = listOf(point("2026-09", "100")),
        breakdowns: List<ReportItem> = emptyList(),
        composition: List<ReportItem> = emptyList(),
        forecastStart: String? = null,
    ) = Report(
        query,
        CurrencyCode("BRL"),
        BigDecimal("100"),
        BigDecimal("10"),
        5.0,
        breakdowns,
        points,
        composition,
        forecastStart,
        0
    )

    private fun point(label: String, value: String, vararg breakdowns: Pair<String, String>) =
        ReportPoint(
            label,
            BigDecimal(value),
            breakdowns.associate { (key, amount) -> key to BigDecimal(amount) })

    // --- Presentation ---

    @Test
    fun heroHidesTotalsAndZeroBreakdowns() {
        val query = ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12))
        val p = report(
            query,
            breakdowns = listOf(
                ReportItem("income", "Income", BigDecimal("500"), "#10B981"),
                ReportItem("projectedIncome", "Projected", BigDecimal.ZERO, "#10B981"),
                ReportItem("netIncome", "Net", BigDecimal("200"), "#6366F1"),
            ),
        ).toPresentation(listOf("Sep"), Today)

        assertEquals(listOf("income"), p.breakdowns.map { it.first.key })
    }

    @Test
    fun netWorthEvolutionStacksLiabilitiesBelowZero() {
        val query = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12))
        val p = report(
            query,
            points = listOf(
                point(
                    "2026-08",
                    "5000",
                    "accounts" to "1000",
                    "assets" to "4500",
                    "liabilities" to "500"
                ),
                point("2026-09", "6000", "accounts" to "2000", "assets" to "4000"),
            ),
        ).toPresentation(listOf("Aug", "Sep"), Today)

        assertEquals(listOf(1000f, 2000f), p.evolution[0].toList())
        assertEquals(listOf(4500f, 4000f), p.evolution[1].toList())
        assertEquals(listOf(-500f, 0f), p.evolution[2].toList())
    }

    @Test
    fun onlyNetWorthHasAnEvolution() {
        val p =
            report(ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12))).toPresentation(
                listOf("Sep"),
                Today,
            )

        assertTrue(p.evolution.isEmpty())
    }

    @Test
    fun categoryTrendsAreSplitByGroup() {
        val query = ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12))
        val p = report(query).copy(
            categoryTrends = listOf(
                CategoryTrend(
                    "rent",
                    "Rent",
                    "#EF4444",
                    BigDecimal("2000"),
                    "expenses",
                    listOf(BigDecimal("1000"), BigDecimal("1000"))
                ),
                CategoryTrend(
                    "unused",
                    "Unused",
                    "#EF4444",
                    BigDecimal.ZERO,
                    "expenses",
                    listOf(BigDecimal.ZERO, BigDecimal.ZERO)
                ),
                CategoryTrend(
                    "salary",
                    "Salary",
                    "#10B981",
                    BigDecimal("5000"),
                    "income",
                    listOf(BigDecimal("2500"), BigDecimal("2500"))
                ),
            ),
        ).toPresentation(listOf("Aug", "Sep"), Today)

        val expenses = p.categoryTrends.getValue(CompositionView.EXPENSES)
        assertEquals(listOf("rent"), expenses.map { it.key })
        assertEquals(listOf(1000f, 1000f), expenses.single().values.toList())
        assertEquals("2000.00", expenses.single().total.amount.toPlainString())
        assertEquals(
            listOf("salary"),
            p.categoryTrends.getValue(CompositionView.INCOME).map { it.key })
    }

    @Test
    fun noCategoryTrendsWithoutData() {
        val p =
            report(ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12))).toPresentation(
                listOf("Sep"),
                Today,
            )

        assertTrue(p.categoryTrends.isEmpty())
    }

    @Test
    fun cashFlowNetViewHasBothGroupsAndTheExpectedFlows() {
        val query = ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6))
        val p = report(
            query,
            breakdowns = listOf(
                ReportItem("startingBalance", "Starting", BigDecimal("1000"), "#6366F1"),
                ReportItem("projectedIncome", "Projected Income", BigDecimal("300"), "#10B981"),
                ReportItem(
                    "projectedExpenses",
                    "Projected Expenses",
                    BigDecimal("1000"),
                    "#F43F5E"
                ),
            ),
            composition = listOf(
                ReportItem("rent", "Rent", BigDecimal("1000"), "#EF4444", "expenses"),
                ReportItem("salary", "Salary", BigDecimal("300"), "#10B981", "income"),
            ),
        ).toPresentation(listOf("Oct"), Today)

        assertEquals(
            listOf("rent", "salary"),
            p.composition.getValue(CompositionView.NET).map { it.item.key })
        val net = p.cashFlowNet!!
        assertEquals(listOf("projectedExpenses", "projectedIncome"), net.flows.map { it.item.key })
        assertEquals("-700.00", net.net.amount.toPlainString())
    }

    @Test
    fun moneyMapFlowsIncomeIntoExpensesAndSurplus() {
        val query = ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12))
        val p = report(
            query,
            composition = listOf(
                ReportItem("salary", "Salary", BigDecimal("1000"), "#10B981", "income"),
                ReportItem("bonus", "Bonus", BigDecimal("200"), "#10B981", "income"),
                ReportItem("rent", "Rent", BigDecimal("600"), "#EF4444", "expenses"),
                ReportItem(
                    "uncategorized",
                    "Uncategorized",
                    BigDecimal("100"),
                    "#6B7280",
                    "expenses"
                ),
                ReportItem("stocks", "Stocks", BigDecimal("300"), "#0EA5E9", "investments"),
            ),
        ).toPresentation(listOf("Sep"), Today)

        val map = p.moneyMap!!
        assertEquals(listOf("salary", "bonus"), map.sources.map { it.key })
        assertEquals(
            listOf("rent", "uncategorized", "stocks", "surplus"),
            map.targets.map { it.key })
        assertEquals(MoneyMapKind.NEUTRAL, map.targets[1].kind)
        assertEquals("200.00", map.targets.last().amount.amount.toPlainString())
        assertEquals("1200.00", map.total.amount.toPlainString())
    }

    @Test
    fun moneyMapShowsADeficitAndFoldsSmallCategories() {
        val query = ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12))
        val expenses =
            (1..11).map { ReportItem("e$it", "E$it", BigDecimal(200 - it), "#EF4444", "expenses") }
        val p = report(
            query,
            composition = expenses + ReportItem(
                "salary",
                "Salary",
                BigDecimal("1000"),
                "#10B981",
                "income"
            )
        )
            .toPresentation(listOf("Sep"), Today)

        val map = p.moneyMap!!
        assertEquals(MoneyMapMaxNodes + 1, map.targets.size)
        assertEquals("other", map.targets.last().key)
        assertEquals("379.00", map.targets.last().amount.amount.toPlainString())
        val deficit = map.sources.last()
        assertEquals(MoneyMapKind.DEFICIT, deficit.kind)
        // 11 expenses of 199..189 = 2134, against 1000 of income.
        assertEquals("1134.00", deficit.amount.amount.toPlainString())
        assertEquals("2134.00", map.total.amount.toPlainString())
    }

    @Test
    fun compositionIsSplitByGroupWithShares() {
        val query = ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12))
        val p = report(
            query,
            composition = listOf(
                ReportItem("food", "Food", BigDecimal("300"), "#F43F5E", "expenses"),
                ReportItem(
                    "uncategorized",
                    "Uncategorized",
                    BigDecimal("100"),
                    "#6B7280",
                    "expenses"
                ),
                ReportItem("salary", "Salary", BigDecimal("1000"), "#10B981", "income"),
                ReportItem("stocks", "Stocks", BigDecimal("50"), "#0EA5E9", "investments"),
            ),
        ).toPresentation(listOf("Sep"), Today)

        val expenses = p.composition.getValue(CompositionView.EXPENSES)
        assertEquals(listOf("food", "uncategorized"), expenses.map { it.item.key })
        assertEquals(0.75, expenses.first().share, 1e-9)
        assertEquals(
            listOf("salary"),
            p.composition.getValue(CompositionView.INCOME).map { it.item.key })
    }

    @Test
    fun seriesComeFromTheBreakdowns() {
        val query = ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6), ReportInterval.DAILY)
        val p = report(
            query,
            points = listOf(
                point("2026-09-25", "1000", "inflow" to "50", "outflow" to "20"),
                point("2026-09-26", "1030", "inflow" to "0", "outflow" to "0"),
                point("2026-09-27", "990", "inflow" to "0", "outflow" to "40"),
            ),
            forecastStart = "2026-09-26",
        ).toPresentation(listOf("25", "26", "27"), Today)

        assertEquals(1, p.forecastIndex)
        assertEquals(listOf(50f, 0f, 0f), p.firstSeries.toList())
        assertEquals(listOf(20f, 0f, 40f), p.secondSeries.toList())
    }

    @Test
    fun cashFlowShowsItsLowestPointAndRunOutDay() {
        val query = ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6))
        val runway =
            CashFlowRunway(BigDecimal("-120.5"), LocalDate(2026, 11, 30), LocalDate(2026, 11, 2))
        val p = report(query).copy(runway = runway).toPresentation(listOf("Sep"), Today)

        assertEquals(Money(BigDecimal("-120.50"), CurrencyCode("BRL")), p.runway!!.lowest)
        assertEquals(LocalDate(2026, 11, 30), p.runway!!.lowestOn)
        assertEquals(LocalDate(2026, 11, 2), p.runway!!.runsOutOn)
        // Older servers send nothing; other reports never show it.
        assertNull(report(query).toPresentation(listOf("Sep"), Today).runway)
        assertNull(
            report(
                ReportQuery(
                    ReportType.NET_WORTH,
                    ReportRange.Months(6)
                )
            ).copy(runway = runway).toPresentation(listOf("Sep"), Today).runway
        )
    }

    @Test
    fun cashFlowSaysWhenTheBalanceIsAlreadyNegative() {
        val query = ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6))
        val today = LocalDate(2026, 11, 30)
        fun runwayFrom(runsOutOn: LocalDate?) = report(query)
            .copy(runway = CashFlowRunway(BigDecimal("-180991.86"), today, runsOutOn))
            .toPresentation(listOf("Nov"), today)
            .runway!!

        // Securo names today when the balance is below zero already: no day ahead to name.
        assertTrue(runwayFrom(today).alreadyNegative)
        assertTrue(runwayFrom(LocalDate(2026, 11, 2)).alreadyNegative)
        assertFalse(runwayFrom(LocalDate(2026, 12, 1)).alreadyNegative)
        assertFalse(runwayFrom(null).alreadyNegative)
    }

    @Test
    fun labelsAreShortAndReadable() {
        assertEquals(
            listOf("Aug", "Sep"),
            labelsFor(listOf("2026-08", "2026-09"), ReportInterval.MONTHLY, Locale.US)
        )
        assertEquals(
            listOf("Dec 25", "Jan 26"),
            labelsFor(listOf("2025-12", "2026-01"), ReportInterval.MONTHLY, Locale.US)
        )
        assertEquals(
            listOf("26 Sep"),
            labelsFor(listOf("2026-09-26"), ReportInterval.DAILY, Locale.US)
        )
        assertEquals(listOf("W39"), labelsFor(listOf("2026-W39"), ReportInterval.WEEKLY, Locale.US))
        assertEquals(listOf("2026"), labelsFor(listOf("2026"), ReportInterval.YEARLY, Locale.US))
    }

    // --- ViewModel ---

    private fun viewModel() =
        ReportsViewModel(repository, choices, accounts, UnconfinedTestDispatcher()).apply {
            today = { LocalDate(2026, 9, 26) }
        }

    @Test
    fun theRangesPickedLastTimeComeBackAndOnlyTheyAreDownloaded() = runTest {
        choices.choices.value = SavedReportSelection(
            presets = mapOf(
                "NET_WORTH" to "SIX_MONTHS",
                "CASH_FLOW" to "NEXT_12_MONTHS",
                "INCOME_EXPENSES" to "CUSTOM"
            ),
            intervals = mapOf("NET_WORTH" to "WEEKLY"),
            customFrom = "2026-01-01",
            customTo = "2026-06-30",
            includeEstimate = true,
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(
            listOf(
                ReportQuery(
                    ReportType.NET_WORTH,
                    ReportRange.Months(6),
                    ReportInterval.WEEKLY
                )
            ), repository.refreshed
        )
        assertEquals(RangePreset.SIX_MONTHS, viewModel.uiState.value.preset)
        assertEquals(ReportInterval.WEEKLY, viewModel.uiState.value.interval)
        viewModel.selectTab(ReportTab.CASH_FLOW)
        advanceUntilIdle()
        assertEquals(RangePreset.NEXT_12_MONTHS, viewModel.uiState.value.preset)
        assertTrue(viewModel.uiState.value.includeEstimate)
        viewModel.selectTab(ReportTab.INCOME_EXPENSES)
        advanceUntilIdle()
        assertEquals(RangePreset.CUSTOM, viewModel.uiState.value.preset)
        assertEquals(LocalDate(2026, 6, 30), viewModel.uiState.value.customTo)
    }

    @Test
    fun choicesThisVersionCannotUseKeepTheDefaults() {
        val saved = SavedReportSelection(
            // Cash flow only looks ahead; "CUSTOM" without a readable range; an unknown name.
            presets = mapOf(
                "CASH_FLOW" to "TWO_YEARS",
                "NET_WORTH" to "CUSTOM",
                "INCOME_EXPENSES" to "FIVE_YEARS"
            ),
            intervals = mapOf("CASH_FLOW" to "YEARLY", "NET_WORTH" to "HOURLY"),
            customFrom = "2026-07-01",
            customTo = "2026-02-30",
        )
        val restored = ReportSelection().restoredFrom(saved)

        assertEquals(ReportSelection().presets, restored.presets)
        assertEquals(ReportSelection().intervals, restored.intervals)
        assertNull(restored.customFrom)
    }

    @Test
    fun changesAreSaved() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.selectTab(ReportTab.CASH_FLOW)
        viewModel.selectInterval(ReportInterval.DAILY)
        viewModel.selectPreset(RangePreset.NEXT_3_MONTHS)
        advanceUntilIdle()

        assertEquals("DAILY", choices.choices.value.intervals["CASH_FLOW"])
        assertEquals("NEXT_3_MONTHS", choices.choices.value.presets["CASH_FLOW"])
        assertEquals("ONE_YEAR", choices.choices.value.presets["NET_WORTH"])
        // A new screen (after a restart) opens with them.
        assertEquals(
            RangePreset.NEXT_3_MONTHS,
            ReportSelection(tab = ReportTab.CASH_FLOW).restoredFrom(choices.choices.value).preset
        )
    }

    @Test
    fun opensOnNetWorthForAYearAndDownloadsIt() = runTest {
        val query = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12))
        repository.serverReports = mapOf(query to report(query))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf(query), repository.refreshed)
        assertEquals(query, viewModel.uiState.value.presentation!!.report.query)
    }

    @Test
    fun theTabsLastReportStaysDimmedWhileTheNextOneDownloads() = runTest {
        val year = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12))
        val half = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(6))
        repository.serverReports = mapOf(year to report(year), half to report(half))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>().also { repository.gate = it }

        viewModel.selectPreset(RangePreset.SIX_MONTHS)
        advanceUntilIdle()
        assertEquals(year, viewModel.uiState.value.presentation!!.report.query)
        assertTrue(viewModel.uiState.value.isShowingPrevious)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(half, viewModel.uiState.value.presentation!!.report.query)
        assertFalse(viewModel.uiState.value.isShowingPrevious)
    }

    @Test
    fun moneyMapRangesEachAskForTheirOwnTotals() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.selectTab(ReportTab.MONEY_MAP)
        advanceUntilIdle()

        RangePreset.forTab(ReportTab.MONEY_MAP).forEach { preset ->
            viewModel.selectPreset(preset)
            advanceUntilIdle()
            // "This month" and "Last month" are worked out from today.
            val expected = preset.range ?: when (preset) {
                RangePreset.THIS_MONTH -> thisMonth(viewModel.today())
                else -> lastMonth(viewModel.today())
            }.let { ReportRange.Custom(it.from, it.to) }
            assertEquals(expected, repository.refreshed.last().range)
            assertEquals(ReportType.INCOME_EXPENSES, repository.refreshed.last().type)
        }
        assertEquals(
            listOf(
                RangePreset.THIS_MONTH,
                RangePreset.LAST_MONTH,
                RangePreset.LAST_30_DAYS,
                RangePreset.THREE_MONTHS,
                RangePreset.SIX_MONTHS,
                RangePreset.YEAR_TO_DATE,
                RangePreset.ONE_YEAR
            ), RangePreset.forTab(ReportTab.MONEY_MAP)
        )
    }

    @Test
    fun periodsStepByTheirOwnLengthAndNeverPastToday() {
        val today = LocalDate(2026, 11, 18)
        // Six months ending today step back to the six whole months before them.
        val six = periodOf(ReportRange.Months(6), today)
        assertEquals(Period(LocalDate(2026, 6, 1), today), six)
        assertEquals(
            Period(LocalDate(2025, 12, 1), LocalDate(2026, 5, 31)),
            shiftedPeriod(six, forward = false, today)
        )
        // Forward from last month reaches this month so far; nothing after a window ending today.
        assertEquals(
            Period(LocalDate(2026, 11, 1), today),
            shiftedPeriod(lastMonth(today), forward = true, today)
        )
        assertEquals(null, shiftedPeriod(thisMonth(today), forward = true, today))
        // Thirty days step by thirty days.
        val days = periodOf(ReportRange.Days(30), today)
        assertEquals(
            Period(LocalDate(2026, 9, 20), LocalDate(2026, 10, 19)),
            shiftedPeriod(days, forward = false, today)
        )
        assertEquals(
            Period(LocalDate(2025, 1, 1), LocalDate(2025, 12, 31)),
            yearPeriod(2025, today)
        )
        assertEquals(Period(LocalDate(2026, 1, 1), today), yearPeriod(2026, today))
    }

    @Test
    fun theStatementReadsTheMonthAndTheOneBeforeAndFollowsTheMonthBar() = runTest {
        val november = LocalDate(2026, 11, 1)
        val viewModel = CategoryStatementViewModel(repository) { november }
        advanceUntilIdle()
        // Offline: the error, nothing kept.
        assertEquals(ReportsError.OFFLINE, viewModel.uiState.value.error)

        viewModel.selectMonth(LocalDate(2026, 10, 1))
        advanceUntilIdle()
        assertEquals(listOf(november, LocalDate(2026, 10, 1)), repository.statementMonths)
        // The change compares magnitudes: spending 500 after 400 is 25% more.
        assertEquals(0.25, changeOf(BigDecimal("-500"), BigDecimal("-400"))!!, 1e-9)
        assertEquals(null, changeOf(BigDecimal("10"), null))
    }

    @Test
    fun aNewFilterDoesNotWaitForTheOldDownload() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        repository.gate = CompletableDeferred()
        advanceUntilIdle()

        // The first download never finishes; the next filter is asked for at once anyway.
        viewModel.selectPreset(RangePreset.SIX_MONTHS)
        advanceUntilIdle()

        assertEquals(
            listOf(ReportRange.Months(12), ReportRange.Months(6)),
            repository.refreshed.map { it.range })
    }

    @Test
    fun eachReportKeepsItsOwnRange() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.selectPreset(RangePreset.SIX_MONTHS)
        viewModel.selectTab(ReportTab.CASH_FLOW)
        advanceUntilIdle()
        assertEquals(RangePreset.NEXT_6_MONTHS, viewModel.uiState.value.preset)

        viewModel.selectTab(ReportTab.NET_WORTH)
        advanceUntilIdle()
        assertEquals(RangePreset.SIX_MONTHS, viewModel.uiState.value.preset)
    }

    @Test
    fun customRangeStartsAtJanuaryFirstAndNeverEndsInTheFuture() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.selectPreset(RangePreset.CUSTOM)
        advanceUntilIdle()
        assertEquals(LocalDate(2026, 1, 1), viewModel.uiState.value.customFrom)
        assertEquals(LocalDate(2026, 9, 26), viewModel.uiState.value.customTo)

        // Ends can never be in the future.
        viewModel.selectCustomRange(LocalDate(2026, 3, 1), LocalDate(2027, 1, 1))
        advanceUntilIdle()
        assertEquals(LocalDate(2026, 9, 26), viewModel.uiState.value.customTo)

        viewModel.selectCustomRange(LocalDate(2025, 1, 1), LocalDate(2025, 6, 15))
        advanceUntilIdle()
        assertTrue(repository.refreshed.last().range is ReportRange.Custom)
    }

    // --- Account filter ---

    private val business =
        AccountCollection("c1", "Business", "#6366F1", setOf("a1", "a2"), setOf("w1"))

    @Test
    fun pickedAccountsNarrowEveryTabAndAreSaved() = runTest {
        accounts.accounts.value = listOf(
            FakeAccountsRepository.account(id = "a1"),
            FakeAccountsRepository.account(id = "a2")
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.applyFilter(collectionId = null, accountIds = setOf("a2"))
        advanceUntilIdle()
        assertEquals(
            ReportQuery(
                ReportType.NET_WORTH,
                ReportRange.Months(12),
                accountIds = setOf("a2")
            ), repository.refreshed.last()
        )
        assertEquals(listOf("a2"), choices.choices.value.accountIds)
        assertEquals("a2", viewModel.uiState.value.filter.singleAccountId)

        viewModel.selectTab(ReportTab.CASH_FLOW)
        advanceUntilIdle()
        assertEquals(setOf("a2"), repository.refreshed.last().accountIds)
    }

    @Test
    fun aCollectionSendsItsWalletsToNetWorthOnly() = runTest {
        repository.serverCollections = listOf(business)
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.applyFilter(collectionId = "c1", accountIds = emptySet())
        advanceUntilIdle()
        assertEquals(setOf("a1", "a2"), repository.refreshed.last().accountIds)
        assertEquals(setOf("w1"), repository.refreshed.last().walletIds)
        assertEquals("c1", choices.choices.value.collection?.id)

        viewModel.selectTab(ReportTab.INCOME_EXPENSES)
        advanceUntilIdle()
        assertEquals(emptySet<String>(), repository.refreshed.last().walletIds)
    }

    @Test
    fun aCollectionOfWalletsOnlyHasNothingForTheAccountReports() = runTest {
        repository.serverCollections = listOf(business.copy(accountIds = emptySet()))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        viewModel.applyFilter(collectionId = "c1", accountIds = emptySet())
        viewModel.selectTab(ReportTab.CASH_FLOW)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isFilterEmpty)
        assertTrue(repository.refreshed.none { it.type == ReportType.CASH_FLOW })
    }

    @Test
    fun savedFilterComesBackWithoutAccountsGoneSince() = runTest {
        accounts.accounts.value = listOf(FakeAccountsRepository.account(id = "a1"))
        choices.choices.value = SavedReportSelection(accountIds = listOf("a1", "deleted"))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(ReportFilter.Accounts(setOf("a1")), viewModel.uiState.value.filter)
        // Only the filtered report is downloaded.
        assertEquals(listOf(setOf("a1")), repository.refreshed.map { it.accountIds })
    }

    @Test
    fun savedAccountsThatAllDisappearedMeanEveryAccount() {
        val saved = SavedReportSelection(accountIds = listOf("gone"))

        assertEquals(
            ReportFilter.All,
            ReportSelection().restoredFrom(saved, knownAccountIds = setOf("a1")).filter
        )
        // Nothing on the device yet: the choice can't be judged and stays.
        assertEquals(
            ReportFilter.Accounts(setOf("gone")),
            ReportSelection().restoredFrom(saved, knownAccountIds = null).filter
        )
    }

    @Test
    fun aSavedCollectionWorksOfflineAndFollowsTheServerOnceRead() = runTest {
        choices.choices.value = SavedReportSelection(
            collection = SavedReportCollection(
                "c1",
                "Business",
                "#6366F1",
                listOf("a1"),
                emptyList()
            )
        )
        repository.serverCollections = null
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(setOf("a1"), repository.refreshed.single().accountIds)
        assertNull(viewModel.uiState.value.filterChoices.collections)

        // Online again: the collection gained an account.
        repository.serverCollections = listOf(business)
        viewModel.reloadCollections()
        advanceUntilIdle()
        assertEquals(setOf("a1", "a2"), repository.refreshed.last().accountIds)

        // Deleted on the web: every account again.
        repository.serverCollections = emptyList()
        viewModel.reloadCollections()
        advanceUntilIdle()
        assertEquals(ReportFilter.All, viewModel.uiState.value.filter)
        assertNull(choices.choices.value.collection)
    }

    @Test
    fun accountsCreatedOfflineAreNotOfferedAndClosedOnesComeLast() {
        val list = filterAccountsOf(
            listOf(
                FakeAccountsRepository.account(id = "c", name = "Closed", isClosed = true),
                FakeAccountsRepository.account(
                    id = "n",
                    name = "New",
                    syncState = SyncState.PENDING_CREATE
                ),
                FakeAccountsRepository.account(id = "b", name = "bank"),
                FakeAccountsRepository.account(id = "a", name = "Amex"),
            ),
        )

        assertEquals(listOf("a", "b", "c"), list.map { it.id })
    }

    @Test
    fun errorsShowWhenNothingIsSaved() = runTest {
        repository.nextError = ReportsError.OFFLINE
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(ReportsError.OFFLINE, viewModel.uiState.value.error)
        assertEquals(null, viewModel.uiState.value.presentation)
    }
}
