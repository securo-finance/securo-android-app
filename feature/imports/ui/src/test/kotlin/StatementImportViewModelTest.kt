package com.usesecuro.feature.imports.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.imports.repositoryapi.ImportOutcome
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import com.usesecuro.feature.imports.repositoryapi.ImportsResult
import com.usesecuro.feature.imports.repositoryapi.RowDirection
import com.usesecuro.feature.imports.repositoryapi.AiStatementRead
import com.usesecuro.feature.imports.repositoryapi.StatementFormat
import com.usesecuro.feature.imports.repositoryapi.StatementOptions
import com.usesecuro.feature.imports.repositoryapi.StatementPreview
import com.usesecuro.feature.imports.testing.FakeStatementImportRepository
import com.usesecuro.feature.imports.testing.FakeStatementImportRepository.Companion.row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatementImportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeStatementImportRepository()
    private val files = FakeDocumentFiles()
    private val accounts = FakeAccountsRepository().apply {
        accounts.value = listOf(account("acc-1", "Checking"), account("closed", "Old", isClosed = true))
    }
    private val categories = FakeCategoriesRepository().apply {
        categories.value = listOf(category("food", "Food"), category("salary", "Salary"))
    }
    private val rows = listOf(
        row("Market", suggestedCategoryId = "food"),
        row("Salary", direction = RowDirection.CREDIT, suggestedCategoryId = "salary"),
        row("Card fee"),
    )

    private fun TestScope.viewModel(accountId: String? = null): StatementImportViewModel {
        val viewModel = StatementImportViewModel(accountId, repository, files, accounts, categories)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun TestScope.pickedCsv(accountId: String? = "acc-1"): StatementImportViewModel {
        repository.previewResult = ImportsResult.Success(StatementPreview(rows, StatementFormat.CSV, csvColumns = listOf("When", "What", "In", "Out")))
        files.put("uri", "oct.csv", "date,description,amount\n".toByteArray())
        return viewModel(accountId).also {
            it.pickFile("uri")
            advanceUntilIdle()
        }
    }

    @Test
    fun pickingAFileReadsItThenPreviews() = runTest {
        val viewModel = pickedCsv()

        val state = viewModel.uiState.value
        assertEquals(listOf("oct.csv" to StatementOptions()), repository.previews)
        assertEquals(PickedStatement("oct.csv", 24), state.file)
        assertEquals(rows, state.preview!!.rows)
        assertEquals(3, state.includedCount)
        assertTrue(state.showsOptions)
        // Only open accounts are offered.
        assertEquals(listOf("acc-1"), state.accounts.map { it.id })
    }

    @Test
    fun readingWithAiShowsTheRowsSuggestedAccountAndNoCsvOptions() = runTest {
        repository.aiAvailable = true
        repository.aiReadResult = ImportsResult.Success(
            AiStatementRead(StatementPreview(rows, format = null), suggestedAccountId = "acc-1", dropped = 1, truncated = false),
        )
        files.put("pdf", "statement.pdf", "%PDF-1.7 bank".toByteArray())
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.aiAvailable)

        viewModel.readWithAi("pdf")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("statement.pdf"), repository.aiReads)
        assertEquals(rows, state.preview!!.rows)
        assertTrue(state.aiMode)
        // No CSV/OFX options in AI mode, and the server's account is proposed.
        assertFalse(state.showsOptions)
        assertEquals("acc-1", state.accountId)
        assertEquals(1, state.aiDropped)
    }

    @Test
    fun aFileThatFailsTheChecksIsNeverSent() = runTest {
        files.put("pdf", "oct.pdf", "%PDF-1.7".toByteArray())
        files.put("renamed", "oct.ofx", "date,amount\n".toByteArray())
        val viewModel = viewModel()

        viewModel.pickFile("pdf")
        advanceUntilIdle()
        assertEquals(FileProblem.NOT_ALLOWED, viewModel.uiState.value.fileProblem)
        viewModel.pickFile("renamed")
        advanceUntilIdle()
        assertEquals(FileProblem.WRONG_CONTENT, viewModel.uiState.value.fileProblem)

        assertTrue(repository.previews.isEmpty())
        assertNull(viewModel.uiState.value.preview)
    }

    @Test
    fun optionChangesPreviewAgainOnceTheyStop() = runTest {
        val viewModel = pickedCsv()

        viewModel.selectDateFormat("DD/MM/YYYY")
        viewModel.setFlipAmount(true)
        viewModel.mapColumn("date", "When")
        advanceTimeBy(100)
        assertEquals(1, repository.previews.size)
        advanceUntilIdle()

        // One preview for the burst, with all three changes.
        assertEquals(2, repository.previews.size)
        assertEquals(StatementOptions(dateFormat = "DD/MM/YYYY", flipAmount = true, columnMapping = mapOf("date" to "When")), repository.previews.last().second)
    }

    @Test
    fun splitColumnsCountOnlyInSplitModeAndDuplicatesNeverPreview() = runTest {
        val viewModel = pickedCsv()

        viewModel.mapColumn("amount", "In")
        advanceUntilIdle()
        viewModel.selectInflowColumn("In")
        viewModel.selectOutflowColumn("Out")
        viewModel.setDetectDuplicates(false)
        advanceUntilIdle()
        // Columns chosen outside split mode change nothing Securo is sent.
        assertEquals(2, repository.previews.size)

        viewModel.setSplitColumns(true)
        advanceUntilIdle()
        assertEquals(3, repository.previews.size)
        // In split mode the two columns replace the amount's mapping.
        assertEquals(StatementOptions(inflowColumn = "In", outflowColumn = "Out"), repository.previews.last().second)
    }

    @Test
    fun includeExcludeAndCategoryChoicesGoIntoTheImport() = runTest {
        val viewModel = pickedCsv()

        viewModel.toggleRow(2)
        viewModel.chooseCategory(0, "salary")
        viewModel.chooseCategory(1, null)
        assertEquals(2, viewModel.uiState.value.includedCount)
        viewModel.import()
        advanceUntilIdle()

        val request = repository.imports.single()
        assertEquals("acc-1", request.accountId)
        assertEquals("oct.csv", request.fileName)
        assertEquals(StatementFormat.CSV, request.format)
        assertTrue(request.detectDuplicates)
        // Every row goes, the left-out one flagged.
        assertEquals(listOf(false, false, true), request.rows.map { it.excluded })
        assertEquals("salary", request.rows[0].categoryId)
        assertFalse(request.rows[0].forceUncategorized)
        // "No category" forces none, over the suggestion.
        assertNull(request.rows[1].categoryId)
        assertTrue(request.rows[1].forceUncategorized)
        // Untouched: Securo uses its suggestion.
        assertNull(request.rows[2].categoryId)
        assertFalse(request.rows[2].forceUncategorized)
    }

    @Test
    fun selectAllAndNoneActOnTheFilteredRows() = runTest {
        val viewModel = pickedCsv()

        viewModel.search("sal")
        viewModel.setVisibleIncluded(false)
        assertEquals(setOf(1), viewModel.uiState.value.review.excluded)
        viewModel.search("")
        viewModel.filterCategory(CategoryFilter.Of("food"))
        assertEquals(listOf(0), viewModel.uiState.value.review.visibleIndices(rows))
        viewModel.filterCategory(CategoryFilter.Uncategorized)
        assertEquals(listOf(2), viewModel.uiState.value.review.visibleIndices(rows))
        viewModel.filterCategory(CategoryFilter.All)
        viewModel.filterInclusion(InclusionFilter.EXCLUDED)
        assertEquals(listOf(1), viewModel.uiState.value.review.visibleIndices(rows))
        viewModel.setVisibleIncluded(true)
        assertTrue(viewModel.uiState.value.review.excluded.isEmpty())
    }

    @Test
    fun importNeedsAnAccountAndReportsTheOutcome() = runTest {
        repository.importResult = ImportsResult.Success(ImportOutcome(imported = 2, skipped = 1, excluded = 0, importLogId = "log-1"))
        val viewModel = pickedCsv(accountId = null)

        viewModel.import()
        advanceUntilIdle()
        assertTrue(repository.imports.isEmpty())

        viewModel.selectAccount("acc-1")
        viewModel.setDetectDuplicates(false)
        viewModel.import()
        advanceUntilIdle()
        assertFalse(repository.imports.single().detectDuplicates)
        assertEquals(2, viewModel.uiState.value.outcome!!.imported)

        viewModel.startOver()
        assertNull(viewModel.uiState.value.file)
        assertNull(viewModel.uiState.value.outcome)
        assertEquals("acc-1", viewModel.uiState.value.accountId)
    }

    @Test
    fun anAccountOpenedFromItsDetailIsPreselectedUnlessClosed() = runTest {
        assertEquals("acc-1", viewModel("acc-1").uiState.value.accountId)
        assertNull(viewModel("closed").uiState.value.accountId)
    }

    @Test
    fun aRefusedPreviewKeepsTheOptionsButNoRows() = runTest {
        val viewModel = pickedCsv()
        repository.previewResult = ImportsResult.Failure(ImportsError.REJECTED, "Failed to parse file: bad date")

        viewModel.selectDateFormat("MM/DD/YYYY")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ImportsError.REJECTED, state.previewError)
        assertEquals("Failed to parse file: bad date", state.previewErrorDetail)
        assertTrue(state.preview!!.rows.isEmpty())
        assertEquals(listOf("When", "What", "In", "Out"), state.preview!!.csvColumns)
        assertFalse(state.canImport)
    }

    @Test
    fun viewersCanNeitherPickNorImport() = runTest {
        val viewModel = pickedCsv()
        viewModel.setCanWrite(false)

        viewModel.import()
        files.put("other", "nov.csv", "a,b\n".toByteArray())
        viewModel.pickFile("other")
        advanceUntilIdle()

        assertTrue(repository.imports.isEmpty())
        assertEquals(1, repository.previews.size)
        assertFalse(viewModel.uiState.value.canImport)
    }

    @Test
    fun theTemplateIsWrittenWhereTheUserChose() = runTest {
        val viewModel = viewModel()

        viewModel.saveTemplate("dest")
        advanceUntilIdle()

        assertEquals("date,description,amount,currency,fx_rate\n", files.written.getValue("dest").decodeToString())
        assertEquals(ImportMessage.TemplateSaved, viewModel.uiState.value.message)
    }
}
