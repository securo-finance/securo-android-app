package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.files.PickProblem
import com.usesecuro.core.files.FileKind
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.files.FakeDocumentRenderer
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAllocation
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDocument
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoiceTransition
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.testing.FakeInvoiceSchedulesRepository
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.PDF_BYTES
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.invoice
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.InvoiceNotice
import com.usesecuro.feature.invoices.repositoryapi.AttachmentDetails
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachmentKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDeduction
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.attachment
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class InvoiceDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeInvoicesRepository()
    private val files = FakeDocumentFiles()
    private val renderer = FakeDocumentRenderer()
    private val events = InvoiceEvents()
    private val rules = FakeTransactionAttachmentsRepository()

    private val schedules by lazy { FakeInvoiceSchedulesRepository(repository) }

    private fun viewModel(id: String = "inv-1") = InvoiceDetailViewModel(id, repository, schedules, events, files, renderer, rules)

    @Test
    fun actionsFollowTheStatusLikeSecuro() {
        val draft = actionsFor(invoice("d", status = InvoiceStatus.DRAFT), canWrite = true)
        assertTrue(draft.canEdit && draft.canIssue && draft.canDelete)
        assertFalse(draft.canVoid || draft.canWriteOff || draft.canReopen || draft.hasStatement || draft.canShare)

        val open = actionsFor(invoice("o"), canWrite = true)
        assertTrue(open.canEditNotes && open.canVoid && open.canWriteOff && open.hasStatement && open.canShare)
        assertFalse(open.canEdit || open.canIssue || open.canDelete || open.canReopen)

        // Money recorded against it: voiding would strand it.
        val paid = invoice("p").copy(allocations = listOf(InvoiceAllocation("a", BigDecimal.TEN, "manual", 0L, null, null)))
        assertFalse(actionsFor(paid, canWrite = true).canVoid)

        val writtenOff = actionsFor(invoice("u", status = InvoiceStatus.UNCOLLECTIBLE), canWrite = true)
        assertTrue(writtenOff.canReopen && writtenOff.canShare)

        assertEquals(InvoiceActions(hasStatement = true), actionsFor(invoice("v", status = InvoiceStatus.VOID), canWrite = true))
        // A supplier's bill: no statement and no public link.
        val bill = actionsFor(invoice("b", direction = InvoiceDirection.PAYABLE), canWrite = true)
        assertFalse(bill.hasStatement || bill.canShare)
    }

    @Test
    fun viewersOnlyLookDownloadAndCopyTheLink() {
        val viewer = actionsFor(invoice("o"), canWrite = false)

        assertEquals(InvoiceActions(hasStatement = true, canShare = true), viewer)
    }

    @Test
    fun loadsTheInvoiceAndIssuesIt() = runTest {
        repository.invoices += invoice("inv-1", status = InvoiceStatus.DRAFT)
        val viewModel = viewModel()
        val changed = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.changed.collect { changed += it } }
        assertEquals(InvoiceStatus.DRAFT, viewModel.uiState.value.invoice?.status)

        viewModel.transition(InvoiceTransition.ISSUE)

        assertEquals(listOf("inv-1" to InvoiceTransition.ISSUE), repository.transitions)
        assertEquals(InvoiceStatus.OPEN, viewModel.uiState.value.invoice?.status)
        assertEquals(DetailMessage.Done(InvoiceTransition.ISSUE), viewModel.uiState.value.message)
        assertEquals(listOf("inv-1"), changed)
        assertNull(viewModel.uiState.value.working)
    }

    @Test
    fun aRefusalKeepsTheInvoiceAndSaysWhy() = runTest {
        repository.invoices += invoice("inv-1", status = InvoiceStatus.DRAFT)
        val viewModel = viewModel()
        repository.writeFailure = InvoicesResult.Failure(InvoicesError.REJECTED, "empty_total", "Nothing to bill")

        viewModel.transition(InvoiceTransition.ISSUE)

        assertEquals(DetailMessage.Failed(InvoicesError.REJECTED, "empty_total", "Nothing to bill"), viewModel.uiState.value.message)
        assertEquals(InvoiceStatus.DRAFT, viewModel.uiState.value.invoice?.status)
    }

    @Test
    fun deletingADraftClosesTheScreenAndAMissingOneToo() = runTest {
        repository.invoices += invoice("inv-1", status = InvoiceStatus.DRAFT)
        val viewModel = viewModel()

        viewModel.delete()

        assertEquals(listOf("inv-1"), repository.deleted)
        assertTrue(viewModel.uiState.value.isGone)
        assertTrue(viewModel("gone").uiState.value.isGone)
    }

    @Test
    fun theShareLinkIsMadeAndTurnedOff() = runTest {
        repository.invoices += invoice("inv-1")
        val viewModel = viewModel()

        viewModel.createLink()
        assertEquals(repository.shareUrl, viewModel.uiState.value.invoice?.shareUrl)
        viewModel.revokeLink()

        assertNull(viewModel.uiState.value.invoice?.shareUrl)
        assertEquals(listOf("inv-1"), repository.revoked)
    }

    @Test
    fun savingThePdfWritesItWhereTheUserChose() = runTest {
        repository.invoices += invoice("inv-1")
        val viewModel = viewModel()

        viewModel.files.prepareSave(InvoiceDocument.INVOICE, "INV-1")
        val pending = viewModel.files.state.value.pendingSave
        assertEquals(PendingSave("INV-1.pdf", FileKind.PDF.mimeType), pending)
        viewModel.files.onPickerShown()
        viewModel.files.saveTo("content://downloads/1")

        assertArrayEquals(PDF_BYTES, files.written["content://downloads/1"])
        assertEquals(FileMessage.Saved("INV-1.pdf"), viewModel.files.state.value.message)
        assertNull(viewModel.files.state.value.pendingSave)
    }

    @Test
    fun aFailedSaveSaysSoAndBackingOutWritesNothing() = runTest {
        repository.invoices += invoice("inv-1")
        val viewModel = viewModel()
        files.problems["content://full"] = FileProblem.NO_SPACE

        viewModel.files.prepareSave(InvoiceDocument.INVOICE, "INV-1")
        viewModel.files.saveTo("content://full")
        assertEquals(FileMessage.Problem(FileProblem.NO_SPACE), viewModel.files.state.value.message)

        viewModel.files.prepareSave(InvoiceDocument.INVOICE, "INV-1")
        viewModel.files.saveTo(null)
        assertTrue(files.written.isEmpty())
    }

    @Test
    fun anAnswerThatIsNotAPdfIsNeitherSavedNorShown() = runTest {
        repository.invoices += invoice("inv-1")
        // An HTML page (a proxy's error, say) where a PDF should be.
        repository.documents["inv-1" to InvoiceDocument.INVOICE] = InvoicesResult.Success("<html>oops</html>".toByteArray())
        // A statement is always a PDF: an image is refused too.
        repository.documents["inv-1" to InvoiceDocument.STATEMENT] = InvoicesResult.Success(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        val viewModel = viewModel()

        viewModel.files.prepareSave(InvoiceDocument.INVOICE, "INV-1")
        assertNull(viewModel.files.state.value.pendingSave)
        assertEquals(FileMessage.Problem(FileProblem.WRONG_CONTENT), viewModel.files.state.value.message)
        viewModel.files.dismissMessage()

        viewModel.files.preview(InvoiceDocument.STATEMENT, "Statement", widthPx = 1080)
        assertNull(viewModel.files.state.value.preview)
        assertEquals(FileMessage.Problem(FileProblem.WRONG_CONTENT), viewModel.files.state.value.message)
        assertTrue(renderer.pdfs.isEmpty() && renderer.images.isEmpty())
    }

    @Test
    fun aPreviewRendersTheCheckedPdfAndARefusalKeepsItsCode() = runTest {
        repository.invoices += invoice("inv-1", isImported = true)
        val viewModel = viewModel()

        viewModel.files.preview(InvoiceDocument.INVOICE, "INV-1", widthPx = 1080)
        assertArrayEquals(PDF_BYTES, renderer.pdfs.single())
        assertEquals(false, viewModel.files.state.value.preview?.isLoading)
        viewModel.files.closePreview()

        repository.documents["inv-1" to InvoiceDocument.INVOICE] = InvoicesResult.Failure(InvoicesError.REJECTED, "no_document_filed", "Attach it")
        viewModel.files.preview(InvoiceDocument.INVOICE, "INV-1", widthPx = 1080)

        assertNull(viewModel.files.state.value.preview)
        assertEquals(FileMessage.Failed(InvoicesError.REJECTED, "no_document_filed", "Attach it"), viewModel.files.state.value.message)
    }

    @Test
    fun anInvoiceChangedElsewhereIsReadAgain() = runTest {
        repository.invoices += invoice("inv-1", status = InvoiceStatus.DRAFT)
        val viewModel = viewModel()
        repository.invoices[0] = repository.invoices[0].copy(notes = "Edited")

        events.notifyChanged("inv-1")

        assertEquals("Edited", viewModel.uiState.first().invoice?.notes)
        assertEquals(LocalDate(2026, 10, 1), viewModel.uiState.value.invoice?.issueDate)
    }

    @Test
    fun onlyOpenInvoicesWithSomethingLeftTakePaymentsAndOnlyWriters() {
        val open = actionsFor(invoice("o"), canWrite = true)
        assertTrue(open.canSettle && open.canUnsettle)
        val settled = invoice("p").copy(balance = BigDecimal.ZERO)
        assertFalse(actionsFor(settled, canWrite = true).canSettle)
        assertTrue(actionsFor(settled, canWrite = true).canUnsettle)
        assertFalse(actionsFor(invoice("d", status = InvoiceStatus.DRAFT), canWrite = true).canSettle)
        val viewer = actionsFor(invoice("o"), canWrite = false)
        assertFalse(viewer.canSettle || viewer.canUnsettle)
    }

    @Test
    fun unlinkingAPaymentAndRemovingADeductionShowSecurosAnswer() = runTest {
        repository.invoices += invoice("inv-1").copy(
            balance = BigDecimal("50.00"),
            allocations = listOf(InvoiceAllocation("a1", BigDecimal("40.00"), "manual", 0L, null, null, "t1")),
            deductions = listOf(InvoiceDeduction("d1", "gateway_fee", BigDecimal("10.00"), null, null, 0L)),
        )
        val viewModel = viewModel()

        viewModel.unlinkPayment("a1")
        assertEquals(DetailMessage.PaymentUnlinked, viewModel.uiState.value.message)
        viewModel.removeDeduction("d1")

        assertEquals(listOf("inv-1" to "a1"), repository.unallocated)
        assertEquals(listOf("inv-1" to "d1"), repository.removedDeductions)
        assertEquals(DetailMessage.DeductionRemoved, viewModel.uiState.value.message)
        assertEquals(BigDecimal("100.00"), viewModel.uiState.value.invoice?.balance)
        assertTrue(viewModel.uiState.value.invoice?.allocations.orEmpty().isEmpty())
    }

    @Test
    fun aNoticeFromThePaymentScreenIsSaidHere() = runTest {
        repository.invoices += invoice("inv-1")
        val viewModel = viewModel()

        events.notify("other", InvoiceNotice.DeductionRecorded)
        assertNull(viewModel.uiState.value.message)
        events.notify("inv-1", InvoiceNotice.PaymentRecorded(withDeduction = true))

        assertEquals(DetailMessage.Notice(InvoiceNotice.PaymentRecorded(withDeduction = true)), viewModel.uiState.value.message)
    }

    @Test
    fun aCheckedDocumentIsUploadedWithItsDetails() = runTest {
        repository.invoices += invoice("inv-1")
        files.put("content://bill", "bill.pdf", PDF_BYTES)
        val viewModel = viewModel()
        val details = AttachmentDetails(InvoiceAttachmentKind.BILL, isPrimary = true, documentNumber = "B-1")

        viewModel.attachments.startUpload(details)
        viewModel.attachments.upload("content://bill")

        val upload = repository.uploads.single()
        assertEquals("bill.pdf", upload.filename)
        assertEquals(FileKind.PDF.mimeType, upload.contentType)
        assertEquals(details, upload.details)
        val state = viewModel.attachments.state.value
        assertEquals(listOf("att-1"), state.attachments?.map { it.id })
        assertEquals(DocumentMessage.Uploaded("bill.pdf"), state.message)
        assertNull(state.pendingDetails)
    }

    @Test
    fun documentsAreRefusedByTypeContentAndCount() = runTest {
        repository.invoices += invoice("inv-1")
        files.put("content://script", "run.exe", PDF_BYTES)
        files.put("content://renamed", "photo.png", PDF_BYTES)
        val viewModel = viewModel()

        viewModel.attachments.startUpload(AttachmentDetails())
        viewModel.attachments.upload("content://script")
        assertEquals(DocumentMessage.Refused("run.exe", PickProblem.TYPE), viewModel.attachments.state.value.message)
        viewModel.attachments.startUpload(AttachmentDetails())
        viewModel.attachments.upload("content://renamed")
        assertEquals(DocumentMessage.Refused("photo.png", PickProblem.CONTENT), viewModel.attachments.state.value.message)
        assertTrue(repository.uploads.isEmpty())

        // An invoice that already holds the server's maximum.
        rules.rules = AttachmentRules.Defaults.copy(maxPerInvoice = 1)
        repository.attachments["inv-2"] = mutableListOf(attachment("att-9"))
        repository.invoices += invoice("inv-2")
        files.put("content://more", "more.pdf", PDF_BYTES)
        val full = viewModel("inv-2")
        assertFalse(full.attachments.state.value.canAdd)
        full.attachments.startUpload(AttachmentDetails())
        full.attachments.upload("content://more")
        assertEquals(DocumentMessage.Refused("more.pdf", PickProblem.COUNT), full.attachments.state.value.message)
        assertTrue(repository.uploads.isEmpty())
    }

    @Test
    fun aDocumentTooLargeIsNotReadAndBackingOutOfThePickerUploadsNothing() = runTest {
        repository.invoices += invoice("inv-1")
        rules.rules = AttachmentRules.Defaults.copy(maxFileSizeBytes = 4)
        files.put("content://big", "big.pdf", PDF_BYTES)
        val viewModel = viewModel()

        viewModel.attachments.startUpload(AttachmentDetails())
        viewModel.attachments.upload(null)
        assertNull(viewModel.attachments.state.value.message)
        viewModel.attachments.startUpload(AttachmentDetails())
        viewModel.attachments.upload("content://big")

        assertEquals(DocumentMessage.Refused("big.pdf", PickProblem.SIZE), viewModel.attachments.state.value.message)
        assertTrue(repository.uploads.isEmpty())
    }

    @Test
    fun savingADocumentDownloadsWithTheLimitChecksAndWrites() = runTest {
        repository.invoices += invoice("inv-1")
        repository.attachments["inv-1"] = mutableListOf(attachment("att-1", filename = "../../nf.pdf"))
        repository.attachmentBytes["att-1"] = PDF_BYTES
        files.problems["content://full"] = FileProblem.NO_SPACE
        val viewModel = viewModel()

        viewModel.attachments.prepareSave(viewModel.attachments.state.value.attachments!!.single())
        // The stored name is made safe before it's suggested.
        assertEquals(PendingSave("nf.pdf", FileKind.PDF.mimeType), viewModel.attachments.state.value.pendingSave)
        viewModel.attachments.saveTo("content://full")
        assertEquals(DocumentMessage.Problem(FileProblem.NO_SPACE), viewModel.attachments.state.value.message)
        viewModel.attachments.prepareSave(viewModel.attachments.state.value.attachments!!.single())
        viewModel.attachments.saveTo("content://ok")

        assertArrayEquals(PDF_BYTES, files.written["content://ok"])
        assertEquals(DocumentMessage.Saved("nf.pdf"), viewModel.attachments.state.value.message)
        assertEquals(listOf(AttachmentRules.Defaults.maxFileSizeBytes), repository.downloadLimits.distinct())
    }

    @Test
    fun aDocumentThatIsNotWhatItsNameSaysIsNeitherShownNorSaved() = runTest {
        repository.invoices += invoice("inv-1")
        repository.attachments["inv-1"] = mutableListOf(attachment("att-1", filename = "nf.pdf"))
        repository.attachmentBytes["att-1"] = "<html>".toByteArray()
        val viewModel = viewModel()
        val document = viewModel.attachments.state.value.attachments!!.single()

        viewModel.attachments.preview(document, widthPx = 1080)
        assertNull(viewModel.attachments.state.value.preview)
        assertEquals(DocumentMessage.Problem(FileProblem.WRONG_CONTENT), viewModel.attachments.state.value.message)
        viewModel.attachments.prepareSave(document)

        assertNull(viewModel.attachments.state.value.pendingSave)
        assertTrue(renderer.pdfs.isEmpty())
    }

    @Test
    fun makingADocumentPrimaryReadsTheInvoiceAgainAndDeletingRemovesIt() = runTest {
        repository.invoices += invoice("inv-1")
        repository.attachments["inv-1"] = mutableListOf(attachment("att-1"), attachment("att-2", details = AttachmentDetails(isPrimary = true)))
        val viewModel = viewModel()
        val first = viewModel.attachments.state.value.attachments!!.first { it.id == "att-1" }

        viewModel.attachments.update(first, AttachmentDetails(InvoiceAttachmentKind.FISCAL, isPrimary = true))
        val list = viewModel.attachments.state.value.attachments!!
        assertEquals(listOf("att-1"), list.filter { it.isPrimary }.map { it.id })
        assertEquals("att-1", list.first().id)

        viewModel.attachments.delete(list.first())
        assertEquals(listOf("att-2"), viewModel.attachments.state.value.attachments?.map { it.id })
        assertEquals(DocumentMessage.Deleted, viewModel.attachments.state.value.message)
    }
}
