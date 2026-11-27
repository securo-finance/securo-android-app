package com.usesecuro.feature.imports.ui.history

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import com.usesecuro.feature.imports.repositoryapi.ImportsResult
import com.usesecuro.feature.imports.testing.FakeStatementImportRepository
import com.usesecuro.feature.imports.testing.FakeStatementImportRepository.Companion.log
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImportHistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeStatementImportRepository()

    private fun TestScope.viewModel(): ImportHistoryViewModel {
        val viewModel = ImportHistoryViewModel(repository, FakeAccountsRepository())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun undoRemovesTheImportAndSaysSo() = runTest {
        repository.historyResult = ImportsResult.Success(listOf(log("l1", "oct.csv"), log("l2")))
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals("USD", viewModel.uiState.value.primaryCurrency)

        viewModel.undo(viewModel.uiState.value.logs!!.first())
        advanceUntilIdle()

        assertEquals(listOf("l1"), repository.undone)
        assertEquals(listOf("l2"), viewModel.uiState.value.logs!!.map { it.id })
        assertEquals(HistoryMessage.Undone("oct.csv"), viewModel.uiState.value.message)
        assertNull(viewModel.uiState.value.undoing)
    }

    @Test
    fun aRefusedUndoKeepsTheImport() = runTest {
        repository.historyResult = ImportsResult.Success(listOf(log("l1")))
        repository.undoResult = ImportsResult.Failure(ImportsError.READ_ONLY)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.undo(log("l1"))
        advanceUntilIdle()

        assertEquals(listOf("l1"), viewModel.uiState.value.logs!!.map { it.id })
        assertEquals(HistoryMessage.Failed(ImportsError.READ_ONLY), viewModel.uiState.value.message)
    }

    @Test
    fun aFailedFirstLoadShowsTheErrorThenRetries() = runTest {
        repository.historyResult = ImportsResult.Failure(ImportsError.OFFLINE)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(ImportsError.OFFLINE, viewModel.uiState.value.error)

        repository.historyResult = ImportsResult.Success(emptyList())
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(emptyList<Any>(), viewModel.uiState.value.logs)
        assertNull(viewModel.uiState.value.error)
    }
}
