@file:OptIn(ExperimentalCoroutinesApi::class)

package com.usesecuro.feature.dashboard.ui

import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetSummary
import com.usesecuro.feature.budgets.testing.FakeBudgetsRepository
import com.usesecuro.feature.dashboard.repositoryapi.BalanceHistory
import com.usesecuro.feature.dashboard.repositoryapi.BaselineDay
import com.usesecuro.feature.dashboard.repositoryapi.CategorySpending
import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSnapshot
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSummary
import com.usesecuro.feature.dashboard.repositoryapi.MonthTotals
import com.usesecuro.feature.dashboard.repositoryapi.UpcomingTransaction
import com.usesecuro.feature.dashboard.testing.FakeDashboardRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import java.util.Locale

class DashboardUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDashboardRepository()
    private val budgets = FakeBudgetsRepository()
    private val september = LocalDate(2026, 9, 1)
    private val august = LocalDate(2026, 8, 1)


    @OptIn(ExperimentalCoroutinesApi::class)
    private val transactions = FakeTransactionsRepository()
    private val connections = FakeConnectionsRepository()
    private val accounts = FakeAccountsRepository()
    private val settings = FakeSettingsRepository()

    private fun viewModel() = DashboardViewModel(
        repository,
        budgets,
        transactions,
        connections,
        accounts,
        settings,
        UnconfinedTestDispatcher(),
        { LocalDate(2026, 9, 15) }) { september }

    @Test
    fun transactionsSentToSecuroRefreshTheDashboard() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        val before = repository.refreshedMonths.size

        transactions.serverChangesFlow.emit(Unit)
        advanceUntilIdle()

        assertEquals(before + 1, repository.refreshedMonths.size)
    }

    // --- Presentation ---

    @Test
    fun smallCategoriesAreGroupedAsOther() {
        // 70, 60, 50, 40, 30, 20, 10.
        val categories = (1..7).map { spending("C$it", (80 - it * 10).toString()) }
        val presentation = snapshot(spending = categories).toPresentation()

        assertEquals(MAX_CATEGORIES + 1, presentation.categories.size)
        val other = presentation.categories.last()
        assertNull(other.name)
        assertEquals(BigDecimal("30.00"), other.total.amount)
        assertEquals(1.0, presentation.categories.sumOf { it.share }, 1e-9)
    }

    @Test
    fun uncategorizedSpendingUsesThePhonesOwnWord() {
        // The server names spending without a category in its own language.
        val categories = listOf(
            spending("Rent", "500"),
            CategorySpending(null, "Sem categoria", "#6B7280", money("300"), 0.0),
        )
        val (rent, uncategorized) = snapshot(spending = categories).toPresentation().categories

        assertEquals("Rent", rent.label(other = "Other", uncategorized = "Uncategorized"))
        assertEquals("Uncategorized", uncategorized.label(other = "Other", uncategorized = "Uncategorized"))
    }

    @Test
    fun otherKeepsItsOwnWordEvenWithUncategorizedInside() {
        val categories = (1..6).map { spending("C$it", (70 - it * 10).toString()) } +
            CategorySpending(null, "Sem categoria", "#6B7280", money("5"), 0.0)
        val other = snapshot(spending = categories).toPresentation().categories.last()

        assertEquals("Other", other.label(other = "Other", uncategorized = "Uncategorized"))
    }

    @Test
    fun donutTotalAddsUpItsSlicesNotSettledExpenses() {
        // Slices count pending and projected spending, so they can exceed the settled expenses.
        val categories = listOf(spending("Rent", "447.38"), spending("Food", "135.86"))
        val presentation = snapshot(expenses = "100", spending = categories).toPresentation()

        assertEquals(BigDecimal("583.24"), presentation.spendingTotal.amount)
    }

    @Test
    fun changesComeFromPreviousMonth() {
        val presentation = snapshot(income = "2000", expenses = "1500").toPresentation()

        // Previous month: 1600 income, 2000 expenses.
        assertEquals(0.25, presentation.incomeChange!!, 1e-9)
        assertEquals(-0.25, presentation.expensesChange!!, 1e-9)
    }

    @Test
    fun aMonthStillGoingIsNotJudged() {
        assertTrue(snapshot().toPresentation(today = LocalDate(2026, 9, 6)).monthInProgress)
        // Its last day, a past month, and no clock: the month's totals are final.
        assertFalse(snapshot().toPresentation(today = LocalDate(2026, 9, 30)).monthInProgress)
        assertFalse(snapshot().toPresentation(today = LocalDate(2026, 10, 2)).monthInProgress)
        assertFalse(snapshot().toPresentation().monthInProgress)

        val spendingIsLower = { change: Double -> change <= 0 }
        assertEquals(Tone.NEUTRAL, changeTone(-0.8, inProgress = true, isGood = spendingIsLower))
        assertEquals(Tone.GOOD, changeTone(-0.8, inProgress = false, isGood = spendingIsLower))
        assertEquals(Tone.BAD, changeTone(0.1, inProgress = false, isGood = spendingIsLower))
    }

    @Test
    fun comingUpTotalsCountEveryRowNotOnlyTheListedOnes() {
        val rows = listOf("1200", "150.50", "89.90", "39.90", "300").mapIndexed { day, amount ->
            upcoming(amount, isIncome = false, day = day + 1)
        } + upcoming("5000", isIncome = true, day = 30)

        val totals = upcomingTotals(rows)!!

        assertEquals(money("1780.30"), totals.bills)
        assertEquals(money("5000"), totals.income)
    }

    @Test
    fun comingUpTotalsLeaveOutASideWithNoRows() {
        val totals = upcomingTotals(listOf(upcoming("100", isIncome = false, day = 5)))!!

        assertEquals(money("100"), totals.bills)
        assertNull(totals.income)
        assertNull(upcomingTotals(emptyList()))
    }

    @Test
    fun comingUpTotalsAreNotShownAcrossCurrencies() {
        val unconverted = upcoming("10", isIncome = false, day = 3)
            .copy(amount = Money(BigDecimal("10.00"), CurrencyCode("USD")))

        assertNull(upcomingTotals(listOf(upcoming("100", isIncome = false, day = 5), unconverted)))
    }

    private fun upcoming(amount: String, isIncome: Boolean, day: Int) = UpcomingTransaction(
        description = "Row $day",
        amount = money(amount),
        isIncome = isIncome,
        date = LocalDate(2026, 9, day),
        categoryName = null,
        categoryColor = null,
    )

    @Test
    fun noPreviousMonthMeansNoChange() {
        val presentation = snapshot(income = "0", trend = emptyList()).toPresentation()

        assertNull(presentation.incomeChange)
        assertNull(presentation.expensesChange)
    }

    @Test
    fun theSummaryLeadsThenWhatNeedsAttentionThenSpending() {
        val all =
            dashboardCards(snapshot(uncategorized = 2).toPresentation(), budgets = budgetSummary())

        assertEquals(
            listOf(
                DashBoardItemsKeys.UPDATED,
                DashBoardItemsKeys.SUMMARY,
                DashBoardItemsKeys.BALANCE_FLOW,
                DashBoardItemsKeys.ATTENTION,
                DashBoardItemsKeys.CATEGORIES,
                DashBoardItemsKeys.BUDGETS,
                DashBoardItemsKeys.TREND,
            ),
            all,
        )
        val plain = dashboardCards(snapshot().toPresentation(), budgets = null)
        assertEquals(
            listOf(
                DashBoardItemsKeys.UPDATED,
                DashBoardItemsKeys.SUMMARY,
                DashBoardItemsKeys.BALANCE_FLOW,
                DashBoardItemsKeys.CATEGORIES
            ),
            plain.take(4),
        )
        assertFalse(DashBoardItemsKeys.BUDGETS in plain)
    }

    @Test
    fun savingsRateIsTheShareOfIncomeLeft() {
        assertEquals(
            SavingsRate(25, Tone.GOOD),
            savingsRate(BigDecimal("2000"), BigDecimal("1500"))
        )
        // Rounded to a whole percent: 0.4% still saved something.
        assertEquals(SavingsRate(0, Tone.GOOD), savingsRate(BigDecimal("1000"), BigDecimal("996")))
        assertEquals(
            SavingsRate(-50, Tone.BAD),
            savingsRate(BigDecimal("1000"), BigDecimal("1500"))
        )
        assertEquals(
            SavingsRate(0, Tone.NEUTRAL),
            savingsRate(BigDecimal("1000"), BigDecimal("1000"))
        )
        // Spending without income: no rate, bad news.
        assertEquals(SavingsRate(null, Tone.BAD), savingsRate(BigDecimal.ZERO, BigDecimal("10")))
        assertEquals(SavingsRate(0, Tone.NEUTRAL), savingsRate(BigDecimal.ZERO, BigDecimal.ZERO))
    }

    @Test
    fun spendingIsProjectedOnlyForTheCurrentMonth() {
        // 300 in 10 days of a 30-day month.
        assertEquals(money("900"), projectedSpend(money("300"), september, LocalDate(2026, 9, 10)))
        assertEquals(money("300"), projectedSpend(money("300"), september, LocalDate(2026, 9, 30)))
        assertNull(projectedSpend(money("300"), august, LocalDate(2026, 9, 10)))
        assertNull(projectedSpend(money("0"), september, LocalDate(2026, 9, 10)))
        assertNull(snapshot().toPresentation().summary.projectedSpend)
        assertEquals(
            money("4500"),
            snapshot().toPresentation(today = LocalDate(2026, 9, 10)).summary.projectedSpend
        )
    }

    @Test
    fun pendingGroupSharesShowOnceTheyReachACent() {
        assertEquals(
            OwedLine(net = money("1050"), pending = money("50"), owedToYou = true),
            owedLine(money("1000"), money("50"))
        )
        assertEquals(
            OwedLine(net = money("975"), pending = money("25"), owedToYou = false),
            owedLine(money("1000"), money("-25"))
        )
        assertNull(owedLine(money("1000"), money("0")))
        assertNull(owedLine(money("1000"), null))
        assertEquals(money("0.01"), owedLine(money("1000"), money("-0.01"))?.pending)
    }

    @Test
    fun theSummaryCarriesCashAndInvestmentAccounts() {
        val summary = snapshot().toPresentation().summary
        assertEquals(money("600"), summary.cashBalance)
        assertEquals(money("400"), summary.investmentAccounts)
    }

    @Test
    fun balancesByCurrencyShowOnlyWithMoreThanOneCurrency() {
        val usd = Money(BigDecimal("10.00"), CurrencyCode("USD"))
        assertTrue(snapshot(byCurrency = listOf(money("1000"))).toPresentation().summary.balanceByCurrency.isEmpty())
        assertEquals(
            listOf(money("1000"), usd),
            snapshot(
                byCurrency = listOf(
                    money("1000"),
                    usd
                )
            ).toPresentation().summary.balanceByCurrency
        )
    }

    @Test
    fun percentagesAreEasyToRead() {
        assertEquals("42%", formatPercent(0.4213, Locale.US))
        assertEquals("4.5%", formatPercent(0.045, Locale.US))
        assertEquals("+12%", formatChange(0.12, Locale.US))
        assertEquals("−8%", formatChange(-0.08, Locale.US))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF112233), parseColor("#112233"))
        assertNull(parseColor("red"))
    }

    // --- ViewModel ---

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun opensOnCurrentMonthAndRefreshesIt() = runTest {
        repository.remoteSnapshots = mapOf(september to snapshot())
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(september), repository.refreshedMonths)
        assertEquals(september, state.presentation?.month)
        assertTrue(state.isCurrentMonth)
        assertFalse(state.isRefreshing)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cannotGoPastCurrentMonthButCanBrowseBack() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.nextMonth()
        advanceUntilIdle()
        assertEquals(september, viewModel.uiState.value.month)

        viewModel.previousMonth()
        advanceUntilIdle()
        assertEquals(august, viewModel.uiState.value.month)
        assertFalse(viewModel.uiState.value.isCurrentMonth)
        assertEquals(listOf(september, august), repository.refreshedMonths)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun changingMonthRefreshesQuietlyAndNeverPassesTheCurrentMonth() = runTest {
        repository.emit(snapshot())
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.selectMonth(LocalDate(2026, 8, 15))
        // No spinner for a month change: the saved copy shows while it updates.
        assertFalse(viewModel.uiState.value.isRefreshing)
        advanceUntilIdle()
        assertEquals(august, viewModel.uiState.value.month)
        assertEquals(september, viewModel.uiState.value.latestMonth)

        viewModel.selectMonth(LocalDate(2026, 12, 1))
        advanceUntilIdle()
        assertEquals(august, viewModel.uiState.value.month)
        assertEquals(listOf(september, august), repository.refreshedMonths)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun offlineKeepsSavedCopyAndReportsError() = runTest {
        repository.emit(snapshot())
        repository.nextRefreshError = DashboardError.OFFLINE
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(DashboardError.OFFLINE, viewModel.uiState.value.error)
        assertEquals(september, viewModel.uiState.value.presentation?.month)

        viewModel.dismissError()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun failedRefreshMarksSavedCopyAsNotUpdatedUntilOneSucceeds() = runTest {
        repository.emit(snapshot())
        repository.nextRefreshError = DashboardError.SERVER_ERROR
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(DashboardError.SERVER_ERROR, viewModel.uiState.value.updateFailure)
        assertEquals(september, viewModel.uiState.value.presentation?.month)

        // The snackbar goes away; the saved copy is still not up to date.
        viewModel.dismissError()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
        assertEquals(DashboardError.SERVER_ERROR, viewModel.uiState.value.updateFailure)

        // A pull that fails again (the server unreachable now) reports the new reason.
        repository.nextRefreshError = DashboardError.OFFLINE
        viewModel.refresh(showProgress = true)
        advanceUntilIdle()
        assertEquals(DashboardError.OFFLINE, viewModel.uiState.value.error)
        assertEquals(DashboardError.OFFLINE, viewModel.uiState.value.updateFailure)
        assertFalse(viewModel.uiState.value.isRefreshing)

        repository.nextRefreshError = null
        viewModel.refresh(showProgress = true)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.updateFailure)
    }

    @Test
    fun failedRefreshIsForgottenOnAnotherMonth() = runTest {
        repository.emit(snapshot())
        repository.nextRefreshError = DashboardError.OFFLINE
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(DashboardError.OFFLINE, viewModel.uiState.value.updateFailure)

        repository.nextRefreshError = null
        viewModel.previousMonth()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.updateFailure)
    }

    // --- Fixtures ---

    private fun money(value: String) = Money(BigDecimal(value).setScale(Money.SCALE), CurrencyCode("BRL"))

    private fun spending(name: String, total: String) =
        CategorySpending(name, name, "#123456", money(total), 0.0)

    private fun snapshot(
        uncategorized: Int = 0,
        byCurrency: List<Money> = emptyList(),
        income: String = "2000",
        expenses: String = "1500",
        spending: List<CategorySpending> = listOf(
            spending("Food", "1000"),
            spending("Rent", "500")
        ),
        trend: List<MonthTotals> = listOf(
            MonthTotals(august, money("1600"), money("2000")),
            MonthTotals(september, money(income), money(expenses)),
        ),
        balanceHistory: BalanceHistory = BalanceHistory(
            currentChange = listOf(money("10"), money("20"), null),
            openingBalance = money("90"),
        ),
    ) = DashboardSnapshot(
        month = september,
        summary = DashboardSummary(
            totalBalance = money("1000"),
            projectedBalance = money("1200"),
            assetsValue = money("0"),
            netWorth = money("1000"),
            cashBalance = money("600"),
            investmentAccounts = money("400"),
            income = money(income),
            expenses = money(expenses),
            projectedIncome = money("0"),
            projectedExpenses = money("0"),
            balanceDate = LocalDate(2026, 9, 2),
            accountsCount = 1,
            uncategorizedCount = uncategorized,
            uncategorizedAmount = money("0"),
            balanceByCurrency = byCurrency,
        ),
        spendingByCategory = spending,
        monthlyTrend = trend,
        balanceHistory = balanceHistory,
        upcoming = emptyList(),
        fetchedAtEpochMillis = 0,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun budgetsCardAddsUpTheMonthsBudgets() = runTest {
        budgets.months.value = mapOf(
            september to com.usesecuro.feature.budgets.repositoryapi.BudgetMonth(
                month = september,
                lines = listOf(
                    FakeBudgetsRepository.line(
                        "food",
                        budget = FakeBudgetsRepository.budget(
                            id = "1",
                            categoryId = "food",
                            amount = "500"
                        ),
                        spent = "450"
                    ),
                    FakeBudgetsRepository.line(
                        "fun",
                        budget = FakeBudgetsRepository.budget(
                            id = "2",
                            categoryId = "fun",
                            amount = "100"
                        ),
                        spent = "150"
                    ),
                    // Spending without a budget is left out.
                    FakeBudgetsRepository.line("rent", budget = null, spent = "1500"),
                ),
                currency = CurrencyCode("BRL"),
                spendingFetchedAtEpochMillis = 0,
            ),
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val summary = viewModel.uiState.value.budgets!!
        assertEquals(BigDecimal("600.00"), summary.totalBudget.amount)
        assertEquals(BigDecimal("600.00"), summary.totalSpent.amount)
        assertEquals(1, summary.overCount)
        assertEquals(1, summary.warningCount)
        assertEquals(listOf(september), budgets.refreshedMonths)

        // No budgets that month: no card.
        viewModel.previousMonth()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.budgets)
    }

    @Test
    fun recentListsTheLatestThatAlreadyHappenedNewestFirst() {
        val today = LocalDate(2026, 9, 15)
        val month = (1..9).map { day ->
            FakeTransactionsRepository.transaction(id = "d$day", date = LocalDate(2026, 9, day * 2))
        }

        val recent = recentTransactions(month, today)

        // The 16th and later are still to come (Upcoming shows them); the five before, newest first.
        assertEquals(listOf("d7", "d6", "d5", "d4", "d3"), recent.map { it.id })
        assertEquals(MAX_RECENT, recent.size)
    }

    @Test
    fun recentShowsATransferOnceByItsMoneyOutSide() {
        val today = LocalDate(2026, 9, 15)
        val out = FakeTransactionsRepository.transaction(
            id = "out", type = TransactionType.DEBIT, accountId = "checking", date = LocalDate(2026, 9, 10),
            transfer = TransferInfo(pairId = "p1", counterpartAccountId = "savings", counterpartAccountName = "Savings"),
        )
        val into = FakeTransactionsRepository.transaction(
            id = "in", type = TransactionType.CREDIT, accountId = "savings", date = LocalDate(2026, 9, 10),
            transfer = TransferInfo(pairId = "p1", counterpartAccountId = "checking", counterpartAccountName = "Checking"),
        )
        val coffee = FakeTransactionsRepository.transaction(id = "coffee", date = LocalDate(2026, 9, 9))

        val recent = recentTransactions(listOf(into, out, coffee), today)

        assertEquals(listOf("out", "coffee"), recent.map { it.id })
    }

    @Test
    fun aTransferWhoseMoneyOutSideIsStillToComeShowsItsOtherSide() {
        val today = LocalDate(2026, 9, 15)
        val out = FakeTransactionsRepository.transaction(
            id = "out", type = TransactionType.DEBIT, accountId = "checking", date = LocalDate(2026, 9, 20),
            transfer = TransferInfo(pairId = "p1", counterpartAccountId = "savings", counterpartAccountName = "Savings"),
        )
        val into = FakeTransactionsRepository.transaction(
            id = "in", type = TransactionType.CREDIT, accountId = "savings", date = LocalDate(2026, 9, 14),
            transfer = TransferInfo(pairId = "p1", counterpartAccountId = "checking", counterpartAccountName = "Checking"),
        )

        assertEquals(listOf("in"), recentTransactions(listOf(out, into), today).map { it.id })
    }

    @Test
    fun recentSitsRightUnderSpendingAndOnlyWithTransactions() {
        val cards = dashboardCards(snapshot().toPresentation(), budgets = budgetSummary(), hasRecent = true)
        assertEquals(cards.indexOf(DashBoardItemsKeys.CATEGORIES) + 1, cards.indexOf(DashBoardItemsKeys.RECENT))
        assertTrue(cards.indexOf(DashBoardItemsKeys.RECENT) < cards.indexOf(DashBoardItemsKeys.BUDGETS))
        if (DashBoardItemsKeys.UPCOMING in cards) {
            assertTrue(cards.indexOf(DashBoardItemsKeys.RECENT) < cards.indexOf(DashBoardItemsKeys.UPCOMING))
        }
        assertFalse(DashBoardItemsKeys.RECENT in dashboardCards(snapshot().toPresentation(), budgets = null))
    }

    @Test
    fun theDashboardShowsTheMonthsRecentTransactions() = runTest {
        transactions.transactions.value = listOf(
            FakeTransactionsRepository.transaction(id = "old", date = LocalDate(2026, 9, 2)),
            FakeTransactionsRepository.transaction(id = "new", date = LocalDate(2026, 9, 14)),
            FakeTransactionsRepository.transaction(id = "later", date = LocalDate(2026, 9, 28)),
            FakeTransactionsRepository.transaction(id = "august", date = LocalDate(2026, 8, 30)),
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("new", "old"), viewModel.uiState.value.recent.map { it.id })

        viewModel.previousMonth()
        advanceUntilIdle()
        assertEquals(listOf("august"), viewModel.uiState.value.recent.map { it.id })
    }

    @Test
    fun onlyFlagsPastTheirReminderDateAreOverdue() {
        val today = LocalDate(2026, 9, 15)
        fun flagged(id: String, due: LocalDate?) =
            FakeTransactionsRepository.transaction(id = id, isFlagged = true).copy(flagDueDate = due)
        val all = listOf(
            flagged("late", LocalDate(2026, 9, 14)),
            flagged("lastYear", LocalDate(2025, 12, 1)),
            flagged("today", today),
            flagged("noDate", null),
            FakeTransactionsRepository.transaction(id = "unflagged").copy(flagDueDate = LocalDate(2026, 9, 1)),
        )

        assertEquals(2, overdueFlagCount(all, today))
    }

    @Test
    fun needsAttentionShowsForOverdueFlagsAndIsLeftOutWhenNothingWaits() {
        val nothing = dashboardCards(snapshot().toPresentation(), budgets = null)
        assertFalse(DashBoardItemsKeys.ATTENTION in nothing)

        val flags = dashboardCards(snapshot().toPresentation(), budgets = null, attention = HomeAttention(overdueFlags = 1))
        // Right under the summary and how the month's balance is going.
        assertEquals(DashBoardItemsKeys.BALANCE_FLOW, flags[flags.indexOf(DashBoardItemsKeys.ATTENTION) - 1])

        val broken = dashboardCards(snapshot().toPresentation(), budgets = null, attention = HomeAttention(brokenConnections = listOf("Nubank")))
        assertTrue(DashBoardItemsKeys.ATTENTION in broken)
    }

    @Test
    fun connectionsThatNeedReconnectingShowOnTheCurrentMonthAndAPullReadsThemAgain() = runTest {
        connections.connectionsResult = ConnectionsResult.Success(
            listOf(
                FakeConnectionsRepository.connection("a", name = "Nubank", status = ConnectionStatus.ERROR),
                FakeConnectionsRepository.connection("b", name = "Itaú"),
                FakeConnectionsRepository.connection("c", name = "Inter", status = ConnectionStatus.EXPIRED),
            ),
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf("Nubank", "Inter"), viewModel.uiState.value.attention.brokenConnections)

        viewModel.previousMonth()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.attention.brokenConnections.isEmpty())

        viewModel.nextMonth()
        connections.connectionsResult = ConnectionsResult.Success(listOf(FakeConnectionsRepository.connection("a", name = "Nubank")))
        viewModel.refresh(showProgress = true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.attention.isEmpty)
    }

    @Test
    fun aFailedConnectionsReadKeepsWhatWasKnown() = runTest {
        connections.connectionsResult = ConnectionsResult.Success(
            listOf(FakeConnectionsRepository.connection("a", name = "Nubank", status = ConnectionStatus.ERROR)),
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        connections.connectionsResult = ConnectionsResult.Failure(ConnectionsError.OFFLINE)
        viewModel.refresh(showProgress = true)
        advanceUntilIdle()
        assertEquals(listOf("Nubank"), viewModel.uiState.value.attention.brokenConnections)
    }

    @Test
    fun overdueFlagsCountOnTheCurrentMonthOnly() = runTest {
        transactions.transactions.value = listOf(
            FakeTransactionsRepository.transaction(id = "late", date = LocalDate(2026, 3, 2), isFlagged = true)
                .copy(flagDueDate = LocalDate(2026, 4, 1)),
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.attention.overdueFlags)

        viewModel.previousMonth()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.attention.overdueFlags)
    }

    @Test
    fun theTrendCardIsOnlyForTheLastSixMonths() {
        val latest = LocalDate(2026, 10, 1)
        assertTrue(showsTrend(LocalDate(2026, 5, 1), latest))
        assertFalse(showsTrend(LocalDate(2026, 4, 1), latest))
        assertFalse(
            dashboardCards(
                snapshot().toPresentation(),
                budgets = null,
                showTrend = false
            ).contains(DashBoardItemsKeys.TREND)
        )
    }

    private fun budgetSummary() = BudgetSummary(
        totalBudget = money("10"),
        totalSpent = money("5"),
        remaining = money("5"),
        usedFraction = 0.5,
        overCount = 0,
        warningCount = 0,
        budgetCount = 1,
    )

    @Test
    fun aCardTurnedOffLeavesHomeAndComesBack() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.setCardShown(DashBoardItemsKeys.CARDS, shown = false)
        advanceUntilIdle()
        assertEquals(setOf(DashBoardItemsKeys.CARDS), viewModel.uiState.value.hiddenCards)
        assertEquals(setOf("credit-cards"), settings.preferences.value.hiddenHomeCards)

        viewModel.setCardShown(DashBoardItemsKeys.CARDS, shown = true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hiddenCards.isEmpty())
    }

    @Test
    fun theSummaryCannotBeTurnedOff() = runTest {
        val viewModel = viewModel()
        viewModel.setCardShown(DashBoardItemsKeys.SUMMARY, shown = false)
        advanceUntilIdle()
        assertTrue(settings.preferences.value.hiddenHomeCards.isEmpty())
    }

    @Test
    fun hiddenCardsLeaveTheListInTheSameOrder() {
        // The shortcut row moved into the FAB menu: an old choice to hide it is ignored.
        val hidden = hiddenHomeCards(setOf("credit-cards", "trend", "shortcuts", "summary", "a-card-from-an-older-version"))
        assertEquals(setOf(DashBoardItemsKeys.CARDS, DashBoardItemsKeys.TREND), hidden)

        val all = dashboardCards(snapshot().toPresentation(), budgets = budgetSummary(), hasRecent = true)
        val shown = dashboardCards(snapshot().toPresentation(), budgets = budgetSummary(), hasRecent = true, hidden = hidden)
        assertEquals(all - hidden, shown)
    }

    // --- Balance evolution ---

    private fun baseline(median: String?, lower: String? = null, upper: String? = null) =
        BaselineDay(median?.let(::money), lower?.let(::money), upper?.let(::money))

    @Test
    fun balanceEvolutionComparesTheLastDayWithTheMedian() {
        val flow = BalanceHistory(
            currentChange = listOf(money("100"), money("-40"), null),
            openingBalance = money("1000"),
            baseline = listOf(baseline("50", "0", "80"), baseline("10", "-20", "30"), baseline("5", "-30", "25")),
        ).toBalanceFlow()!!

        assertEquals(money("-40"), flow.periodChange)
        assertTrue(flow.hasBand)
        assertNull(flow.comparisonMonth)
        // Day 2: −40 is 50 below the median of 10.
        assertEquals(BalanceFlowFooter(2, money("10"), money("50"), BalanceFlowFooter.Direction.BELOW), flow.footer)
    }

    @Test
    fun aDifferenceTooSmallForTheCurrencyIsEqualAndTwoMonthsHaveNoBand() {
        // Yen have no decimals: 0.40 apart shows as the same amount, so it reads "equals".
        fun yen(value: String) = Money(BigDecimal(value), CurrencyCode("JPY"))
        val flow = BalanceHistory(
            currentChange = listOf(yen("100.40")),
            baseline = listOf(BaselineDay(yen("100.00"), null, null)),
        ).toBalanceFlow()!!

        assertEquals(BalanceFlowFooter.Direction.EQUAL, flow.footer!!.direction)
        assertFalse(flow.hasBand)
    }

    @Test
    fun aSingleComparisonMonthIsTheReference() {
        val flow = BalanceHistory(
            currentChange = listOf(money("30"), money("60")),
            comparison = listOf(money("20"), money("80")),
            comparisonMonth = august,
        ).toBalanceFlow()!!

        assertEquals(august, flow.comparisonMonth)
        assertEquals(listOf(money("20"), money("80")), flow.reference)
        assertEquals(BalanceFlowFooter.Direction.BELOW, flow.footer!!.direction)
        assertFalse(flow.hasBand)
    }

    @Test
    fun noReferenceOnTheLastDayMeansNoSentence() {
        val flow = BalanceHistory(currentChange = listOf(money("30"))).toBalanceFlow()!!

        assertEquals(money("30"), flow.periodChange)
        assertNull(flow.footer)
    }

    @Test
    fun balanceEvolutionShowsOnlyOnceTheMonthHasABalance() {
        val empty = snapshot(balanceHistory = BalanceHistory(currentChange = listOf(null, null))).toPresentation()

        assertNull(empty.balanceFlow)
        // What a copy saved before the opening balance was kept maps to (all days empty).
        assertNull(snapshot(balanceHistory = BalanceHistory()).toPresentation().balanceFlow)
        assertFalse(DashBoardItemsKeys.BALANCE_FLOW in dashboardCards(empty, budgets = null))
        val cards = dashboardCards(snapshot().toPresentation(), budgets = null)
        assertEquals(cards.indexOf(DashBoardItemsKeys.SUMMARY) + 1, cards.indexOf(DashBoardItemsKeys.BALANCE_FLOW))
        // It can be turned off like the other cards.
        assertTrue(DashBoardItemsKeys.BALANCE_FLOW in hiddenHomeCards(setOf("balance-flow")))
        val hidden = dashboardCards(snapshot().toPresentation(), budgets = null, hidden = setOf(DashBoardItemsKeys.BALANCE_FLOW))
        assertFalse(DashBoardItemsKeys.BALANCE_FLOW in hidden)
    }
}
