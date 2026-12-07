package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiStatus
import com.usesecuro.feature.documentai.repositoryapi.ReceiptTransactionDraft
import com.usesecuro.feature.documentai.testing.FakeDocumentAiRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class ReceiptReaderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val documentAi = FakeDocumentAiRepository()
    private val files = FakeDocumentFiles()
    private val accounts = FakeAccountsRepository()
    private val pdf = "%PDF-1.7 rest".toByteArray()

    private fun viewModel() = ReceiptReaderViewModel(documentAi, files, accounts)

    @Test
    fun readingAReceiptShowsItsResult() = runTest {
        files.put("content://receipt", "receipt.pdf", pdf)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.readReceipt("content://receipt")
        advanceUntilIdle()

        assertEquals(documentAi.nextRead, viewModel.uiState.value.result)
    }

    @Test
    fun aSlowReadCanBeLeft() = runTest {
        files.put("content://receipt", "receipt.pdf", pdf)
        documentAi.readGate = CompletableDeferred()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.readReceipt("content://receipt")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.reading)

        viewModel.cancelReading()
        documentAi.readGate?.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.reading)
        assertNull(viewModel.uiState.value.result)
    }

    @Test
    fun attachingSendsItToTheRepositoryAndClosesTheSheet() = runTest {
        files.put("content://receipt", "receipt.pdf", pdf)
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.readReceipt("content://receipt")
        advanceUntilIdle()

        viewModel.attach("tx-7")
        advanceUntilIdle()

        assertEquals(listOf("ext-1" to "tx-7"), documentAi.attached)
        assertNull(viewModel.uiState.value.result)
    }

    @Test
    fun creatingSendsTheReviewedDraft() = runTest {
        files.put("content://receipt", "receipt.pdf", pdf)
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.readReceipt("content://receipt")
        advanceUntilIdle()

        val draft = ReceiptTransactionDraft("acc", BigDecimal("12.50"), "USD", LocalDate(2026, 11, 25), "Lunch", isCredit = false, categoryId = null)
        viewModel.create(draft)
        advanceUntilIdle()

        assertEquals(listOf(draft), documentAi.created)
        assertNull(viewModel.uiState.value.result)
    }

    @Test
    fun theActionIsHiddenWhenTheWorkspaceHasNoConnection() = runTest {
        documentAi.status = DocumentAiStatus.Unavailable
        files.put("content://receipt", "receipt.pdf", pdf)
        val viewModel = viewModel()
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.canUse)
        viewModel.readReceipt("content://receipt")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.result)
    }
}
