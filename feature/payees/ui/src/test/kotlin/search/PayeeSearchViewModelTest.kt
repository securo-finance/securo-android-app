package com.usesecuro.feature.payees.ui.search

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository.Companion.payee
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PayeeSearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakePayeesRepository().apply {
        payees.value = listOf(
            payee("p1", "Café Aroma", type = PayeeType.COMPANY, favorite = true),
            payee("p2", "Ana", type = PayeeType.PERSON).copy(notes = "Rent for the flat"),
            payee("p3", "Uber").copy(email = "receipts@uber.com"),
        )
    }

    private fun TestScope.searchViewModel() = PayeeSearchViewModel(repository, StandardTestDispatcher(testScheduler))

    @Test
    fun anEmptyQueryListsEveryPayeeByName() = runTest {
        val viewModel = searchViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.results.collect {} }
        advanceUntilIdle()

        val results = viewModel.results.value!!
        assertEquals(listOf("p2", "p1", "p3"), results.payees.map { it.id })
        assertEquals(3, results.total)
    }

    @Test
    fun matchesNameNotesAndEmailIgnoringCaseAndAccents() = runTest {
        val viewModel = searchViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.results.collect {} }

        viewModel.onQueryChange("CAFE")
        advanceUntilIdle()
        assertEquals(listOf("p1"), viewModel.results.value!!.payees.map { it.id })

        viewModel.onQueryChange("rent")
        advanceUntilIdle()
        assertEquals(listOf("p2"), viewModel.results.value!!.payees.map { it.id })

        viewModel.onQueryChange("uber.com")
        advanceUntilIdle()
        assertEquals(listOf("p3"), viewModel.results.value!!.payees.map { it.id })
    }

    @Test
    fun nothingMatchingLeavesNoResultsButKeepsTheTotal() = runTest {
        val viewModel = searchViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.results.collect {} }

        viewModel.onQueryChange("zebra")
        advanceUntilIdle()

        val results = viewModel.results.value!!
        assertTrue(results.payees.isEmpty())
        assertEquals(3, results.total)
        assertEquals("zebra", viewModel.query.value)
    }
}
