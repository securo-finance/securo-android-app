package com.usesecuro.feature.rules.ui

import com.usesecuro.core.files.DEFAULT_IMPORT_LIMIT_BYTES
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import com.usesecuro.feature.rules.testing.FakeMatchingRepository
import com.usesecuro.feature.rules.testing.FakeRulesRepository
import com.usesecuro.feature.rules.ui.matching.MatchingViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** Exporting and importing rules and matching sets through the system file picker. */
@OptIn(ExperimentalCoroutinesApi::class)
class RulesFilesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val files = FakeDocumentFiles()
    private val messages = RuleMessages()
    private val rules = FakeRulesRepository()

    private fun TestScope.rulesViewModel() = RulesViewModel(
        repository = rules,
        categoriesRepository = FakeCategoriesRepository(),
        payeesRepository = FakePayeesRepository(),
        accountsRepository = FakeAccountsRepository(),
        messages = messages,
        documentFiles = files,
    ).also { viewModel -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} } }

    private fun matchingViewModel() = MatchingViewModel(FakeMatchingRepository(), messages, files)

    @Test
    fun exportIsSaved() = runTest {
        val viewModel = rulesViewModel()
        advanceUntilIdle()

        viewModel.export("content://downloads/rules.json")
        advanceUntilIdle()

        assertEquals(RulesMessage.Exported, viewModel.uiState.value.message)
        assertEquals("{}", files.written["content://downloads/rules.json"]?.decodeToString())
    }

    @Test
    fun anExportThatCouldNotBeWrittenIsNotReportedAsExported() = runTest {
        files.problems["content://downloads/rules.json"] = FileProblem.WRITE_FAILED
        val viewModel = rulesViewModel()
        advanceUntilIdle()

        viewModel.export("content://downloads/rules.json")
        advanceUntilIdle()

        assertEquals(RulesMessage.FileFailed(FileProblem.WRITE_FAILED), viewModel.uiState.value.message)
    }

    @Test
    fun aTooLargeImportIsSaidSoNotCalledInvalid() = runTest {
        files.put("content://big", "rules.json", ByteArray((DEFAULT_IMPORT_LIMIT_BYTES + 1).toInt()))
        val viewModel = rulesViewModel()
        advanceUntilIdle()

        viewModel.pickImport("content://big")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(RulesMessage.FileFailed(FileProblem.TOO_LARGE, DEFAULT_IMPORT_LIMIT_BYTES), state.message)
        assertNull(state.error)
        assertNull(state.pendingImport)
    }

    @Test
    fun anUnreadableImportIsSaidSo() = runTest {
        files.problems["content://gone"] = FileProblem.UNREADABLE
        val viewModel = rulesViewModel()
        advanceUntilIdle()

        viewModel.pickImport("content://gone")
        advanceUntilIdle()

        assertEquals(RulesMessage.FileFailed(FileProblem.UNREADABLE, DEFAULT_IMPORT_LIMIT_BYTES), viewModel.uiState.value.message)
    }

    @Test
    fun aReadableImportAsksToConfirm() = runTest {
        files.put("content://export", "my-rules.json", "{}".toByteArray())
        val viewModel = rulesViewModel()
        advanceUntilIdle()

        viewModel.pickImport("content://export")
        advanceUntilIdle()

        assertEquals(PendingImport("my-rules.json", 2), viewModel.uiState.value.pendingImport)
    }

    @Test
    fun aTooLargeExportFromTheServerIsItsOwnError() = runTest {
        val viewModel = rulesViewModel()
        advanceUntilIdle()
        rules.nextFailure = RulesResult.Failure(RulesError.TOO_LARGE)

        viewModel.export("content://downloads/rules.json")
        advanceUntilIdle()

        assertEquals(RulesError.TOO_LARGE, viewModel.uiState.value.error)
        assertNull(files.written["content://downloads/rules.json"])
    }

    @Test
    fun matchingExportFailureIsReported() = runTest {
        files.problems["content://downloads/matching.json"] = FileProblem.NO_SPACE
        val viewModel = matchingViewModel()
        advanceUntilIdle()

        viewModel.export("reconciliation.match_transfer", "content://downloads/matching.json")
        advanceUntilIdle()

        assertEquals(RulesMessage.FileFailed(FileProblem.NO_SPACE), messages.message.value)
    }

    @Test
    fun matchingTooLargeImportIsReported() = runTest {
        files.put("content://big", "matching.json", ByteArray((DEFAULT_IMPORT_LIMIT_BYTES + 1).toInt()))
        val viewModel = matchingViewModel()
        advanceUntilIdle()

        viewModel.pickImport("reconciliation.match_transfer", "content://big")
        advanceUntilIdle()

        assertEquals(RulesMessage.FileFailed(FileProblem.TOO_LARGE, DEFAULT_IMPORT_LIMIT_BYTES), messages.message.value)
        assertNull(viewModel.uiState.value.pendingImport)
    }
}
