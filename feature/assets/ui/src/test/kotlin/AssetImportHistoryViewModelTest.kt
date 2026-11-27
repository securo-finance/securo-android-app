package com.usesecuro.feature.assets.ui

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.assets.repositoryapi.AssetImportLog
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import com.usesecuro.feature.assets.ui.importing.AssetImportHistoryMessage
import com.usesecuro.feature.assets.ui.importing.AssetImportHistoryViewModel
import com.usesecuro.feature.assets.ui.trades.TradeEvents
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AssetImportHistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAssetsRepository()
    private val logs = listOf(AssetImportLog("o2", "new.csv", "csv", 12, 2), AssetImportLog("o1", "old.csv", "csv", 3, 1))

    @Test
    fun loadsThePastImports() = runTest {
        repository.history = AssetsResult.Success(logs)

        val viewModel = AssetImportHistoryViewModel(repository, TradeEvents())

        assertEquals(logs, viewModel.uiState.value.logs)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun aFailedFirstLoadShowsTheErrorInsteadOfAList() = runTest {
        repository.history = AssetsResult.Failure(AssetsError.OFFLINE)

        val viewModel = AssetImportHistoryViewModel(repository, TradeEvents())

        assertNull(viewModel.uiState.value.logs)
        assertEquals(AssetsError.OFFLINE, viewModel.uiState.value.error)
    }

    @Test
    fun undoRemovesTheImportFromTheList() = runTest {
        repository.history = AssetsResult.Success(logs)
        val viewModel = AssetImportHistoryViewModel(repository, TradeEvents())

        viewModel.undo(logs.first())

        assertEquals(listOf("o2"), repository.undone)
        assertEquals(listOf("o1"), viewModel.uiState.value.logs?.map { it.id })
        assertEquals(AssetImportHistoryMessage.Undone("new.csv"), viewModel.uiState.value.message)
    }

    @Test
    fun aRefusedUndoKeepsTheImportAndSaysWhy() = runTest {
        repository.history = AssetsResult.Success(logs)
        repository.nextUndo = AssetsResult.Failure(AssetsError.READ_ONLY)
        val viewModel = AssetImportHistoryViewModel(repository, TradeEvents())

        viewModel.undo(logs.first())

        assertEquals(2, viewModel.uiState.value.logs?.size)
        assertEquals(AssetImportHistoryMessage.Failed(AssetsError.READ_ONLY), viewModel.uiState.value.message)
        assertNull(viewModel.uiState.value.undoing)
    }
}
