package com.usesecuro.feature.accounts.ui

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.connectivity.FakeNetworkMonitor
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.ui.list.AccountsViewModel
import com.usesecuro.feature.accounts.ui.list.NetWorthFigures
import com.usesecuro.feature.accounts.ui.list.netWorthOf
import com.usesecuro.feature.dashboard.repositoryapi.BalanceHistory
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSnapshot
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSummary
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository
import com.usesecuro.feature.dashboard.testing.FakeDashboardRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

private val BRL = CurrencyCode("BRL")

/** The accounts list's top card: net worth (the available balance is on the Dashboard). */
class NetWorthCardTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val accounts = FakeAccountsRepository()
    private val dashboard = FakeDashboardRepository()
    private val september = LocalDate(2026, 9, 1)

    private fun viewModel() =
        AccountsViewModel(accounts, FakeNetworkMonitor(), dashboard, FakeConnectionsRepository()) { september }

    @Test
    fun netWorthComesFromTheSavedDashboard() {
        assertNull(netWorthOf(null))
        assertEquals(
            NetWorthFigures(money("5000"), money("1000"), money("4000"), money("1200")),
            netWorthOf(snapshot(september))
        )
    }

    @Test
    fun vsLastMonthComesFromTheBalanceHistory() {
        // Today's account balance 1100 against last month's last day 1000 -> +10%.
        val withHistory = snapshot(september).copy(
            balanceHistory = BalanceHistory(
                currentMonth = listOf(money("1000"), money("1100")),
                previousMonth = listOf(money("900"), money("1000")),
            )
        )
        assertEquals(0.10, netWorthOf(withHistory)!!.vsLastMonth!!, 1e-9)

        // Server sent only this month: the baseline falls back to its first day (1000 -> 1050 = +5%).
        val currentOnly = snapshot(september).copy(
            balanceHistory = BalanceHistory(
                currentMonth = listOf(money("1000"), money("1050")),
                previousMonth = emptyList(),
            )
        )
        assertEquals(0.05, netWorthOf(currentOnly)!!.vsLastMonth!!, 1e-9)

        // Only this month's first day is known: today against itself would always read "+0%".
        val firstDayOnly = snapshot(september).copy(
            balanceHistory = BalanceHistory(
                currentMonth = listOf(money("1000"), null, null),
                previousMonth = emptyList(),
            )
        )
        assertNull(netWorthOf(firstDayOnly)!!.vsLastMonth)

        // Nothing to compare against: no change.
        assertNull(netWorthOf(snapshot(september))!!.vsLastMonth)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cardFollowsThisMonthsDashboardOnly() = runTest {
        accounts.accounts.value = listOf(FakeAccountsRepository.account(id = "checking"))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        // Never downloaded: no card.
        assertNull(viewModel.uiState.value.netWorth)

        dashboard.emit(snapshot(september))
        // Another month's copy isn't this month's net worth.
        dashboard.emit(snapshot(LocalDate(2026, 8, 1), netWorth = "1"))
        advanceUntilIdle()

        assertEquals(
            NetWorthFigures(money("5000"), money("1000"), money("4000"), money("1200")),
            viewModel.uiState.value.netWorth
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun onlyAPullDownloadsThisMonthsDashboard() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(emptyList<LocalDate>(), dashboard.refreshedMonths)

        viewModel.refresh(showProgress = true)
        advanceUntilIdle()
        assertEquals(listOf(september), dashboard.refreshedMonths)
    }

    private fun money(value: String) = Money(BigDecimal(value).setScale(Money.SCALE), BRL)

    private fun summary(netWorth: String = "5000") = DashboardSummary(
        // Securo's total already includes the assets (4000): 1000 in accounts.
        totalBalance = money("5000"),
        projectedBalance = money("5200"),
        assetsValue = money("4000"),
        netWorth = money(netWorth),
        cashBalance = money("700"),
        investmentAccounts = money("300"),
        income = money("0"),
        expenses = money("0"),
        projectedIncome = money("0"),
        projectedExpenses = money("0"),
        balanceDate = september,
        accountsCount = 1,
        uncategorizedCount = 0,
        uncategorizedAmount = money("0"),
    )

    private fun snapshot(month: LocalDate, netWorth: String = "5000") = DashboardSnapshot(
        month = month,
        summary = summary(netWorth),
        spendingByCategory = emptyList(),
        monthlyTrend = emptyList(),
        balanceHistory = BalanceHistory(emptyList(), emptyList()),
        upcoming = emptyList(),
        fetchedAtEpochMillis = 0L,
    )
}
