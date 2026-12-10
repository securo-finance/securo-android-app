@file:OptIn(ExperimentalCoroutinesApi::class)

package com.usesecuro.feature.transactions.ui.search

import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.CategoryLine
import java.math.BigDecimal
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertTrue
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TransactionSearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val transactions = FakeTransactionsRepository().apply {
        this.transactions.value = listOf(
            transaction(id = "1", description = "Café Central", date = LocalDate(2026, 9, 5)),
            transaction(id = "2", description = "Uber", date = LocalDate(2026, 3, 2)),
            transaction(id = "3", description = "Uber", date = LocalDate(2025, 12, 20)),
        )
    }
    private val accounts = FakeAccountsRepository().apply { primaryCurrency.value = CurrencyCode("BRL") }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun showsEverythingThenFiltersAcrossMonthsAndYears() = runTest {
        val viewModel = TransactionSearchViewModel(transactions, accounts, FakeCategoriesRepository(), FakeGroupsRepository(), FakeDocumentFiles(), UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.results.collect {} }
        advanceUntilIdle()
        assertEquals(3, viewModel.results.value!!.transactions.size)

        viewModel.onQueryChange("uber")
        advanceUntilIdle()
        val results = viewModel.results.value!!
        // One flat list, newest first.
        assertEquals(listOf(LocalDate(2026, 3, 2), LocalDate(2025, 12, 20)), results.transactions.map { it.listDate })
        assertEquals(3, results.onDevice)

        // Accents don't matter.
        viewModel.onQueryChange("cafe")
        advanceUntilIdle()
        assertEquals(listOf("1"), viewModel.results.value!!.transactions.map { it.id })
    }

    @Test
    fun selectsResultsAndDeletesThemInBulk() = runTest {
        val viewModel = TransactionSearchViewModel(transactions, accounts, FakeCategoriesRepository(), FakeGroupsRepository(), FakeDocumentFiles(), UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.results.collect {} }
        viewModel.onQueryChange("uber")
        advanceUntilIdle()

        viewModel.selection.selectAll(viewModel.results.value!!.transactions)
        assertEquals(setOf("2", "3"), viewModel.selection.state.value.selected)
        viewModel.selection.delete()
        advanceUntilIdle()

        assertEquals(listOf("1"), transactions.transactions.value.map { it.id })
        assertEquals(2, viewModel.selection.state.value.outcome!!.result.changed)
        assertEquals(emptySet<String>(), viewModel.selection.state.value.selected)
    }

    private fun TestScope.viewModel(): TransactionSearchViewModel {
        val viewModel = TransactionSearchViewModel(transactions, accounts, FakeCategoriesRepository(), FakeGroupsRepository(), FakeDocumentFiles(), UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.results.collect {} }
        return viewModel
    }

    @Test
    fun openedForFlagsShowsEveryMonthsFlaggedOnesUntilTheChipIsOff() = runTest {
        transactions.transactions.value = transactions.transactions.value.map { if (it.id == "1" || it.id == "3") it.copy(isFlagged = true) else it }
        val viewModel = viewModel()

        viewModel.openOnly(SearchOnly.FLAGGED)
        advanceUntilIdle()
        assertEquals(listOf("1", "3"), viewModel.results.value!!.transactions.map { it.id })

        viewModel.clearOnly()
        // Opening again (a rotation) doesn't bring the filter back.
        viewModel.openOnly(SearchOnly.FLAGGED)
        advanceUntilIdle()
        assertEquals(3, viewModel.results.value!!.transactions.size)
    }

    @Test
    fun openedForNoCategoryListsEveryMonthsUncategorizedButNotSplitsIgnoredOrTransfers() = runTest {
        transactions.transactions.value = listOf(
            transaction(id = "this-month", categoryId = null, categoryName = null, date = LocalDate(2026, 12, 3)),
            transaction(id = "last-year", categoryId = null, categoryName = null, date = LocalDate(2025, 4, 9)),
            transaction(id = "food", date = LocalDate(2026, 12, 4)),
            transaction(id = "ignored", categoryId = null, categoryName = null, isIgnored = true),
            transaction(id = "split", categoryId = null, categoryName = null).copy(
                categoryLines = listOf(CategoryLine("food", "Food", Money(BigDecimal("10.00"), CurrencyCode("BRL")))),
            ),
        )
        val viewModel = viewModel()

        viewModel.openOnly(SearchOnly.UNCATEGORIZED)
        advanceUntilIdle()
        assertEquals(listOf("this-month", "last-year"), viewModel.results.value!!.transactions.map { it.id })

        // Given a category in place, a row leaves the list: it drains as the person works through it.
        viewModel.setCategory("this-month", "food")
        advanceUntilIdle()
        assertEquals(listOf("last-year"), viewModel.results.value!!.transactions.map { it.id })
    }

    @Test
    fun securosMatchesJoinTheDevicesEvenWhenTheDeviceWouldNotMatchThem() = runTest {
        val viewModel = viewModel()
        // Securo matched this one on a field the device doesn't search.
        transactions.nextServerSearch = TransactionsResult.Success(
            listOf(transaction(id = "old", description = "Ride home", date = LocalDate(2022, 1, 4))),
        )
        viewModel.onQueryChange("uber")
        advanceUntilIdle()
        viewModel.searchServer()
        advanceUntilIdle()

        val results = viewModel.results.value!!
        assertEquals(listOf("uber"), transactions.serverSearches)
        assertEquals(listOf("2", "3", "old"), results.transactions.map { it.id })
        assertEquals(ServerSearch.Found("uber", listOf("old"), 1), results.server)

        // Another text: Securo's answer no longer applies.
        viewModel.onQueryChange("uber ride")
        advanceUntilIdle()
        assertEquals(ServerSearch.Idle, viewModel.results.value!!.server)
        assertTrue(viewModel.results.value!!.transactions.none { it.id == "old" })
    }

    @Test
    fun inTheUncategorizedListSecurosMatchesStayUncategorized() = runTest {
        transactions.transactions.value = emptyList()
        val viewModel = viewModel()
        viewModel.openOnly(SearchOnly.UNCATEGORIZED)
        // Securo searches everything: one match has a category, the other doesn't.
        transactions.nextServerSearch = TransactionsResult.Success(
            listOf(
                transaction(id = "ride-food", description = "Ride", date = LocalDate(2022, 1, 4)),
                transaction(id = "ride-none", description = "Ride", categoryId = null, categoryName = null, date = LocalDate(2022, 1, 5)),
            ),
        )
        viewModel.onQueryChange("uber")
        advanceUntilIdle()
        viewModel.searchServer()
        advanceUntilIdle()

        assertEquals(listOf("ride-none"), viewModel.results.value!!.transactions.map { it.id })
        // The footer counts only the match that belongs to this list.
        assertEquals(ServerSearch.Found("uber", listOf("ride-none"), 1), viewModel.results.value!!.server)
    }

    @Test
    fun offlineTheServerSearchSaysItNeedsAConnection() = runTest {
        val viewModel = viewModel()
        transactions.nextServerSearch = TransactionsResult.Failure(TransactionsError.OFFLINE)
        // Nothing to search for yet.
        viewModel.searchServer()
        assertTrue(transactions.serverSearches.isEmpty())

        viewModel.onQueryChange("cafe")
        viewModel.searchServer()
        advanceUntilIdle()

        assertEquals(ServerSearch.Failed("cafe", TransactionsError.OFFLINE), viewModel.results.value!!.server)
        // The device's matches stay.
        assertEquals(listOf("1"), viewModel.results.value!!.transactions.map { it.id })
    }
}
