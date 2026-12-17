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
        // Today's change +100 on an opening (last month's close) of 1000 -> +10%.
        val withHistory = snapshot(september).copy(
            balanceHistory = BalanceHistory(
                currentChange = listOf(money("50"), money("100"), null),
                openingBalance = money("1000"),
            )
        )
        assertEquals(0.10, netWorthOf(withHistory)!!.vsLastMonth!!, 1e-9)

        // A negative opening balance: the change is still read against its size.
        val inDebt = snapshot(september).copy(
            balanceHistory = BalanceHistory(currentChange = listOf(money("50")), openingBalance = money("-500"))
        )
        assertEquals(0.10, netWorthOf(inDebt)!!.vsLastMonth!!, 1e-9)

        // A copy saved before the opening balance was kept, or a zero one: nothing to compare against.
        val noOpening = snapshot(september).copy(balanceHistory = BalanceHistory(currentChange = listOf(money("50"))))
        assertNull(netWorthOf(noOpening)!!.vsLastMonth)
        val zeroOpening = snapshot(september).copy(
            balanceHistory = BalanceHistory(currentChange = listOf(money("50")), openingBalance = money("0"))
        )
        assertNull(netWorthOf(zeroOpening)!!.vsLastMonth)

        // No balance yet: no change.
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
        balanceHistory = BalanceHistory(),
        upcoming = emptyList(),
        fetchedAtEpochMillis = 0L,
    )
}
