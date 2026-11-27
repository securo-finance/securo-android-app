package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.files.PickProblem
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.files.FakeDocumentRenderer
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachment
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.feature.transactions.ui.attachments.AttachmentMessage
import com.usesecuro.feature.transactions.ui.attachments.AttachmentsViewModel
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AttachmentsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionAttachmentsRepository()
    private val files = FakeDocumentFiles()
    private val pdf = "%PDF-1.7 rest".toByteArray()

    private fun viewModel() = AttachmentsViewModel(
        transactionId = "tx",
        repository = repository,
        settingsRepository = FakeSettingsRepository(),
        renderer = FakeDocumentRenderer(),
        documentFiles = files,
    )

    @Test
    fun uploadsAPickedFileUnderItsSafeName() = runTest {
        // A type the server allows and the app doesn't render, so no thumbnail is drawn (Android-only).
        repository.rules = AttachmentRules.Defaults.copy(extensions = AttachmentRules.Defaults.extensions + "csv")
        val csv = "date,amount".toByteArray()
        files.put("content://data", "../../data.csv", csv)
        val viewModel = viewModel()

        viewModel.upload(listOf("content://data"))

        assertEquals(listOf("data.csv"), viewModel.uiState.value.attachments?.map { it.filename })
        assertArrayEquals(csv, repository.files.values.single())
    }

    @Test
    fun aFileOverTheLimitIsRefusedAsTooLarge() = runTest {
        repository.rules = AttachmentRules.Defaults.copy(maxFileSizeBytes = 4)
        files.put("content://big", "big.pdf", pdf)
        val viewModel = viewModel()

        viewModel.upload(listOf("content://big"))

        assertEquals(AttachmentMessage.Rejected("big.pdf", PickProblem.SIZE), viewModel.uiState.value.message)
        assertTrue(repository.files.isEmpty())
    }

    @Test
    fun anUnreadableFileIsRefused() = runTest {
        files.put("content://gone", "gone.pdf", pdf)
        files.problems["content://gone"] = FileProblem.UNREADABLE
        val viewModel = viewModel()

        viewModel.upload(listOf("content://gone"))

        assertEquals(AttachmentMessage.Rejected("attachment", PickProblem.UNREADABLE), viewModel.uiState.value.message)
    }

    @Test
    fun aRefusedTypeIsNeverRead() = runTest {
        files.put("content://tool", "tool.exe", "MZ".toByteArray())
        val viewModel = viewModel()

        viewModel.upload(listOf("content://tool"))

        assertEquals(AttachmentMessage.Rejected("tool.exe", PickProblem.TYPE), viewModel.uiState.value.message)
    }

    @Test
    fun downloadSavesWhereTheUserChose() = runTest {
        val attachment = saved()
        val viewModel = viewModel()

        viewModel.saveTo(attachment, "content://downloads/receipt")

        assertEquals(AttachmentMessage.Saved, viewModel.uiState.value.message)
        assertArrayEquals(pdf, files.written["content://downloads/receipt"])
    }

    @Test
    fun aFailedWriteIsAFileProblemNotAServerError() = runTest {
        val attachment = saved()
        files.problems["content://downloads/receipt"] = FileProblem.WRITE_FAILED
        val viewModel = viewModel()

        viewModel.saveTo(attachment, "content://downloads/receipt")

        assertEquals(AttachmentMessage.SaveFailed(FileProblem.WRITE_FAILED), viewModel.uiState.value.message)
        assertEquals(listOf("content://downloads/receipt"), files.discarded)
    }

    @Test
    fun aTooLargeDownloadIsSaidSo() = runTest {
        val attachment = saved()
        val viewModel = viewModel()
        repository.failNext = TransactionsError.TOO_LARGE

        viewModel.saveTo(attachment, "content://downloads/receipt")

        assertEquals(AttachmentMessage.Failed(TransactionsError.TOO_LARGE, null), viewModel.uiState.value.message)
    }

    /** A file already attached to the transaction; a text file, so no thumbnail is rendered (PdfRenderer is Android-only). */
    private fun saved(): TransactionAttachment {
        val attachment = TransactionAttachment("att-1", "receipt.txt", "text/plain", pdf.size.toLong(), LocalDate(2026, 10, 1))
        repository.files[attachment.id] = pdf
        return attachment
    }
}
