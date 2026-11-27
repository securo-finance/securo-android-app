package com.usesecuro.feature.assets.ui

import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.ImportOrder
import com.usesecuro.feature.assets.repositoryapi.ImportPreview
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.ui.importing.AssetImportViewModel
import com.usesecuro.feature.assets.ui.trades.TradeEvents
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AssetImportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAssetsRepository()
    private val files = FakeDocumentFiles()

    private val tradeEvents = TradeEvents()

    private fun TestScope.viewModel() = AssetImportViewModel(repository, files, tradeEvents).also { viewModel ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun aPickedFileIsPreviewed() = runTest {
        files.put("content://orders", "orders.csv", "ticker,date,quantity,price".toByteArray())
        val viewModel = viewModel()

        viewModel.pickFile("content://orders")

        assertEquals("orders.csv", viewModel.uiState.value.fileName)
        assertNull(viewModel.uiState.value.fileProblem)
        assertEquals(1, repository.previews.size)
    }

    @Test
    fun aFileOverFiveMegabytesIsTooLarge() = runTest {
        files.put("content://huge", "huge.csv", ByteArray(5 * 1024 * 1024 + 1) { 'a'.code.toByte() })
        val viewModel = viewModel()

        viewModel.pickFile("content://huge")

        assertEquals(FileProblem.TOO_LARGE, viewModel.uiState.value.fileProblem)
        assertTrue(repository.previews.isEmpty())
    }

    @Test
    fun anUnreadableFileIsReportedInsteadOfCrashing() = runTest {
        files.problems["content://gone"] = FileProblem.UNREADABLE
        val viewModel = viewModel()

        viewModel.pickFile("content://gone")

        assertEquals(FileProblem.UNREADABLE, viewModel.uiState.value.fileProblem)
        assertTrue(repository.previews.isEmpty())
    }

    @Test
    fun theTemplateIsSavedWhereTheUserChose() = runTest {
        val viewModel = viewModel()

        viewModel.saveTemplate("content://downloads/template.csv")

        assertTrue(viewModel.uiState.value.templateSaved)
        assertEquals("ticker*,date*,quantity*,price*", files.written["content://downloads/template.csv"]?.decodeToString())
    }

    @Test
    fun aTemplateThatCouldNotBeWrittenIsNotReportedAsSaved() = runTest {
        files.problems["content://downloads/template.csv"] = FileProblem.WRITE_FAILED
        val viewModel = viewModel()

        viewModel.saveTemplate("content://downloads/template.csv")

        assertFalse(viewModel.uiState.value.templateSaved)
        assertEquals(FileProblem.WRITE_FAILED, viewModel.uiState.value.templateProblem)
    }

    @Test
    fun aFileWithAnotherExtensionIsNotReadOrSent() = runTest {
        files.put("content://sheet", "orders.xlsx", "ticker,date".toByteArray())
        val viewModel = viewModel()

        viewModel.pickFile("content://sheet")

        assertEquals(FileProblem.NOT_ALLOWED, viewModel.uiState.value.fileProblem)
        assertTrue(repository.previews.isEmpty())
    }

    @Test
    fun aBinaryFileNamedCsvIsWrongContent() = runTest {
        files.put("content://image", "orders.csv", byteArrayOf(0x50, 0x4B, 3, 4, 0, 0, 1, 2))
        val viewModel = viewModel()

        viewModel.pickFile("content://image")

        assertEquals(FileProblem.WRONG_CONTENT, viewModel.uiState.value.fileProblem)
        assertTrue(repository.previews.isEmpty())
    }

    @Test
    fun aViewerCanNeitherPickNorImport() = runTest {
        files.put("content://orders", "orders.csv", "ticker,date,quantity,price".toByteArray())
        val viewModel = viewModel()
        viewModel.setCanWrite(false)

        viewModel.pickFile("content://orders")
        viewModel.import()

        assertNull(viewModel.uiState.value.fileName)
        assertTrue(repository.previews.isEmpty())
        assertTrue(repository.imports.isEmpty())
    }

    @Test
    fun anImportShowsTheResultAndTellsTheTransactionsTab() = runTest {
        files.put("content://orders", "orders.csv", "ticker,date,quantity,price".toByteArray())
        repository.nextPreview = AssetsResult.Success(ImportPreview(listOf(order), emptyList(), emptyList(), emptyList(), null, 1, 0, 0))
        val viewModel = viewModel()
        viewModel.pickFile("content://orders")
        val told = async(UnconfinedTestDispatcher(testScheduler)) { tradeEvents.changed.first() }

        viewModel.import()

        assertEquals(1, viewModel.uiState.value.result?.imported)
        assertEquals(listOf(listOf(order)), repository.imports)
        assertTrue(told.isCompleted)

        viewModel.clearResult()
        assertNull(viewModel.uiState.value.result)
        assertNull(viewModel.uiState.value.preview)
    }

    private val order = ImportOrder(2, "AAPL", LocalDate(2026, 1, 2), TradeKind.BUY, BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO, null, null, null, null)
}
