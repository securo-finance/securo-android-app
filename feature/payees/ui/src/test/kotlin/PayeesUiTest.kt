package com.usesecuro.feature.payees.ui

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository.Companion.payee
import com.usesecuro.feature.payees.ui.editor.PayeeEditorViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PayeesUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakePayeesRepository()
    private val list = listOf(
        payee("p1", "Café Aroma", count = 3, type = PayeeType.COMPANY, favorite = true),
        payee("p2", "Ana", count = 10, type = PayeeType.PERSON),
        payee("p3", "Uber", count = 5),
    )

    @Test
    fun filtersAndSortCombine() {
        assertEquals(listOf("p2"), list.filteredBy(PayeeFilters(type = PayeeType.PERSON)).map { it.id })
        assertEquals(listOf("p1"), list.filteredBy(PayeeFilters(favoritesOnly = true)).map { it.id })
        assertEquals(listOf("p2", "p3", "p1"), list.filteredBy(PayeeFilters(sort = PayeeSort.TRANSACTIONS)).map { it.id })
        assertEquals(listOf("p2", "p1", "p3"), list.filteredBy(PayeeFilters()).map { it.id })
    }

    @Test
    fun mergeKeepsTheBusiestPayeeByDefault() {
        assertEquals("p2", defaultMergeTarget(list)!!.id)
    }

    @Test
    fun mergingSendsTheSourcesAndClearsTheSelection() = runTest {
        repository.payees.value = list
        val viewModel = PayeesViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.toggleSelection("p1")
        viewModel.toggleSelection("p3")
        assertEquals(setOf("p1", "p3"), viewModel.uiState.value.selected)

        viewModel.merge("p3", listOf("p1"))
        advanceUntilIdle()

        assertEquals(listOf("p3" to listOf("p1")), repository.merges)
        assertTrue(viewModel.uiState.value.selected.isEmpty())
        assertEquals(7, viewModel.uiState.value.merged!!.transactionsReassigned)
    }

    @Test
    fun theFormSavesNameTypeAndNotes() = runTest {
        val viewModel = PayeeEditorViewModel(null, repository)
        advanceUntilIdle()

        assertEquals(false, viewModel.uiState.value.canSave)
        viewModel.onFormChange(viewModel.uiState.value.form.copy(name = "   "))
        assertEquals(false, viewModel.uiState.value.canSave)
        viewModel.onFormChange(viewModel.uiState.value.form.copy(name = "Ana", type = PayeeType.PERSON, notes = "Rent"))
        assertTrue(viewModel.uiState.value.canSave)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(com.usesecuro.feature.payees.repositoryapi.PayeeDraft("Ana", PayeeType.PERSON, "Rent"), repository.created.single())
        assertTrue(viewModel.uiState.value.isDone)
    }
}
