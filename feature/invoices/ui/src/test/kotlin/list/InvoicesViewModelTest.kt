package com.usesecuro.feature.invoices.ui.list

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.invoice
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.Today
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class InvoicesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeInvoicesRepository()
    private val events = InvoiceEvents()

    private fun TestScope.viewModel(): InvoicesViewModel {
        val viewModel = InvoicesViewModel(repository, FakeAccountsRepository(), events, Today { LocalDate(2026, 10, 28) })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun startsOnThisYearsReceivablesWithTheSummaryAndCounts() = runTest {
        repository.invoices += invoice("a")
        repository.invoices += invoice("b", status = InvoiceStatus.DRAFT)

        val state = viewModel().uiState.value

        assertEquals(InvoiceDirection.RECEIVABLE, state.direction)
        assertEquals(2026, state.year)
        assertEquals(listOf("a", "b"), state.invoices?.map { it.id })
        assertEquals(2, state.counts[InvoiceFilter.ALL])
        assertEquals(1, state.counts[InvoiceFilter.DRAFT])
        assertEquals("USD", state.primaryCurrency)
        assertEquals(FakeInvoicesRepository.ListCall(InvoiceDirection.RECEIVABLE, InvoiceFilter.ALL, 2026, 0, InvoicesRepository.PAGE_SIZE), repository.listCalls.single())
    }

    @Test
    fun pagesThroughTheListAsItScrolls() = runTest {
        repeat(InvoicesRepository.PAGE_SIZE * 2 + 3) { repository.invoices += invoice("inv-$it") }
        val viewModel = viewModel()

        assertEquals(InvoicesRepository.PAGE_SIZE, viewModel.uiState.value.invoices?.size)
        viewModel.loadMore()
        viewModel.loadMore()
        viewModel.loadMore()

        val state = viewModel.uiState.value
        assertEquals(InvoicesRepository.PAGE_SIZE * 2 + 3, state.invoices?.size)
        assertNull(state.nextOffset)
        assertEquals(listOf(0, 50, 100), repository.listCalls.map { it.offset })
    }

    @Test
    fun filtersDirectionAndYearReloadFromTheStart() = runTest {
        repository.invoices += invoice("open")
        repository.invoices += invoice("bill", direction = InvoiceDirection.PAYABLE, issueDate = LocalDate(2025, 3, 1))
        val viewModel = viewModel()

        viewModel.selectFilter(InvoiceFilter.OPEN)
        viewModel.selectDirection(InvoiceDirection.PAYABLE)
        assertEquals(emptyList<String>(), viewModel.uiState.value.invoices?.map { it.id })
        viewModel.selectYear(null)

        assertEquals(listOf("bill"), viewModel.uiState.value.invoices?.map { it.id })
        val last = repository.listCalls.last()
        assertEquals(FakeInvoicesRepository.ListCall(InvoiceDirection.PAYABLE, InvoiceFilter.OPEN, null, 0, InvoicesRepository.PAGE_SIZE), last)
    }

    @Test
    fun aWorkspaceWithoutInvoicingSaysSoOnce() = runTest {
        repository.readFailure = InvoicesResult.Failure(InvoicesError.NOT_AVAILABLE)

        val state = viewModel().uiState.value

        assertTrue(state.isNotAvailable)
        assertNull(state.error)
        assertNull(state.message)
    }

    @Test
    fun aFailedFirstLoadShowsTheErrorAndALaterOneASnackbar() = runTest {
        repository.readFailure = InvoicesResult.Failure(InvoicesError.OFFLINE)
        val viewModel = viewModel()
        assertEquals(InvoicesError.OFFLINE, viewModel.uiState.value.error)

        repository.readFailure = null
        viewModel.refresh()
        assertEquals(emptyList<String>(), viewModel.uiState.value.invoices?.map { it.id })
        repository.readFailure = InvoicesResult.Failure(InvoicesError.OFFLINE)
        viewModel.refresh(showProgress = true)

        val state = viewModel.uiState.value
        assertEquals(InvoicesError.OFFLINE, state.message)
        assertEquals(false, state.isRefreshing)
    }

    @Test
    fun anInvoiceChangedElsewhereReloadsTheList() = runTest {
        val viewModel = viewModel()
        repository.invoices += invoice("new")

        events.notifyChanged("new")

        assertEquals(listOf("new"), viewModel.uiState.value.invoices?.map { it.id })
    }
}
