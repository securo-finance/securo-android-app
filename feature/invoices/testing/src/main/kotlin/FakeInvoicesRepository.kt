package com.usesecuro.feature.invoices.testing

import com.usesecuro.feature.invoices.repositoryapi.AgingBuckets
import com.usesecuro.feature.invoices.repositoryapi.AttachmentDetails
import com.usesecuro.feature.invoices.repositoryapi.DeductionInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAllocation
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachment
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDeduction
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLink
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsUpdate
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.PaymentCandidate
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDocument
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDraft
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFacets
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoicePage
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSummary
import com.usesecuro.feature.invoices.repositoryapi.InvoiceTransition
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/**
 * Invoices in memory. [invoices] is what the server holds, newest first; the list pages through it
 * like Securo. Set a `*Result` to make that call fail; every change is recorded.
 */
class FakeInvoicesRepository : InvoicesRepository {
    val invoices = mutableListOf<Invoice>()
    var settings = InvoiceSettings()
    var summaryResult: InvoicesResult<InvoiceSummary> = InvoicesResult.Success(emptySummary)
    var facetsResult: InvoicesResult<InvoiceFacets>? = null

    /** Makes every read fail with this, e.g. [InvoicesError.NOT_AVAILABLE] for a workspace without invoicing. */
    var readFailure: InvoicesResult.Failure? = null
    var writeFailure: InvoicesResult.Failure? = null
    var documents = mutableMapOf<Pair<String, InvoiceDocument>, InvoicesResult<ByteArray>>()
    var shareUrl = "https://securo.example.com/i/token-1"

    /** Each list call's (direction, filter, year, offset). */
    val listCalls = mutableListOf<ListCall>()
    val created = mutableListOf<Pair<InvoiceDraft, Boolean>>()
    val updatedDrafts = mutableListOf<Pair<String, InvoiceDraft>>()
    val updatedNotes = mutableListOf<Triple<String, String, String>>()
    val deleted = mutableListOf<String>()
    val transitions = mutableListOf<Pair<String, InvoiceTransition>>()
    val shared = mutableListOf<String>()
    val revoked = mutableListOf<String>()

    /** The server's latest transactions, offered when recording a payment. */
    var candidates = mutableListOf<PaymentCandidate>()
    val candidateCalls = mutableListOf<InvoiceDirection>()
    val allocations = mutableListOf<Triple<String, String, BigDecimal>>()
    val unallocated = mutableListOf<Pair<String, String>>()
    val deductions = mutableListOf<Pair<String, DeductionInput>>()
    val removedDeductions = mutableListOf<Pair<String, String>>()

    /** Fails only deductions (e.g. after a payment went through). */
    var deductFailure: InvoicesResult.Failure? = null

    /** Each invoice's documents, primary first like Securo. */
    val attachments = mutableMapOf<String, MutableList<InvoiceAttachment>>()
    val attachmentBytes = mutableMapOf<String, ByteArray>()
    val uploads = mutableListOf<Upload>()
    val attachmentUpdates = mutableListOf<Pair<String, AttachmentDetails>>()
    val deletedAttachments = mutableListOf<String>()
    val downloadLimits = mutableListOf<Long>()

    var issuer = IssuerProfile(legalName = null, address = null)
    val settingsUpdates = mutableListOf<InvoiceSettingsUpdate>()
    val issuerUpdates = mutableListOf<IssuerProfile>()
    val logoUploads = mutableListOf<Upload>()
    var logoBytes: ByteArray = PNG_BYTES
    var logoRemovals = 0

    class Upload(val filename: String, val contentType: String, val bytes: ByteArray, val details: AttachmentDetails?)

    data class ListCall(val direction: InvoiceDirection, val filter: InvoiceFilter, val year: Int?, val offset: Int, val limit: Int)

    override suspend fun settings(): InvoicesResult<InvoiceSettings> = readFailure ?: InvoicesResult.Success(settings)

    override suspend fun summary(direction: InvoiceDirection): InvoicesResult<InvoiceSummary> = readFailure ?: summaryResult

    override suspend fun facets(direction: InvoiceDirection, year: Int?): InvoicesResult<InvoiceFacets> = readFailure ?: facetsResult
        ?: InvoicesResult.Success(
            InvoiceFacets(
                years = invoices.map { it.issueDate.year }.distinct().sortedDescending(),
                counts = InvoiceFilter.entries.associateWith { filter -> invoices.count { it.direction == direction && filter.matches(it.state) } },
            ),
        )

    override suspend fun list(direction: InvoiceDirection, filter: InvoiceFilter, year: Int?, offset: Int, limit: Int): InvoicesResult<InvoicePage> {
        listCalls += ListCall(direction, filter, year, offset, limit)
        readFailure?.let { return it }
        val all = invoices.filter { it.direction == direction && (year == null || it.issueDate.year == year) }
        val page = all.drop(offset).take(limit)
        return InvoicesResult.Success(InvoicePage(page.filter { filter.matches(it.state) }, (offset + page.size).takeIf { page.size >= limit }))
    }

    override suspend fun invoice(id: String): InvoicesResult<Invoice> =
        readFailure ?: invoices.firstOrNull { it.id == id }?.let { InvoicesResult.Success(it) } ?: InvoicesResult.Failure(InvoicesError.NOT_FOUND)

    override suspend fun create(draft: InvoiceDraft, asDraft: Boolean): InvoicesResult<Invoice> {
        created += draft to asDraft
        writeFailure?.let { return it }
        val issued = !asDraft && settings.issuesOnCreate
        val invoice = invoice(
            id = "inv-${invoices.size + 1}",
            status = if (issued) InvoiceStatus.OPEN else InvoiceStatus.DRAFT,
            total = draft.total ?: BigDecimal.ZERO,
            direction = draft.direction,
        )
        invoices.add(0, invoice)
        return InvoicesResult.Success(invoice)
    }

    override suspend fun updateDraft(id: String, draft: InvoiceDraft): InvoicesResult<Invoice> {
        updatedDrafts += id to draft
        writeFailure?.let { return it }
        return replace(id) { it.copy(currency = draft.currency, total = draft.total ?: it.total) }
    }

    override suspend fun updateNotes(id: String, notes: String, internalNotes: String): InvoicesResult<Invoice> {
        updatedNotes += Triple(id, notes, internalNotes)
        writeFailure?.let { return it }
        return replace(id) { it.copy(notes = notes, internalNotes = internalNotes) }
    }

    override suspend fun delete(id: String): InvoicesResult<Unit> {
        deleted += id
        writeFailure?.let { return it }
        invoices.removeAll { it.id == id }
        return InvoicesResult.Success(Unit)
    }

    override suspend fun transition(id: String, transition: InvoiceTransition): InvoicesResult<Invoice> {
        transitions += id to transition
        writeFailure?.let { return it }
        val (status, state) = when (transition) {
            InvoiceTransition.ISSUE, InvoiceTransition.REOPEN -> InvoiceStatus.OPEN to InvoiceState.OPEN
            InvoiceTransition.VOID -> InvoiceStatus.VOID to InvoiceState.VOID
            InvoiceTransition.UNCOLLECTIBLE -> InvoiceStatus.UNCOLLECTIBLE to InvoiceState.UNCOLLECTIBLE
        }
        return replace(id) { it.copy(status = status, state = state) }
    }

    override suspend fun download(id: String, document: InvoiceDocument): InvoicesResult<ByteArray> =
        readFailure ?: documents[id to document] ?: InvoicesResult.Success(PDF_BYTES)

    override suspend fun share(id: String): InvoicesResult<String> {
        shared += id
        writeFailure?.let { return it }
        replace(id) { it.copy(shareUrl = shareUrl) }
        return InvoicesResult.Success(shareUrl)
    }

    override suspend fun revokeShare(id: String): InvoicesResult<Unit> {
        revoked += id
        writeFailure?.let { return it }
        replace(id) { it.copy(shareUrl = null) }
        return InvoicesResult.Success(Unit)
    }

    override suspend fun paymentCandidates(direction: InvoiceDirection): InvoicesResult<List<PaymentCandidate>> {
        candidateCalls += direction
        return readFailure ?: InvoicesResult.Success(candidates.toList())
    }

    override suspend fun allocate(id: String, transactionId: String, amount: BigDecimal): InvoicesResult<Invoice> {
        allocations += Triple(id, transactionId, amount)
        writeFailure?.let { return it }
        return replace(id) { invoice ->
            val allocation = InvoiceAllocation("alloc-${allocations.size}", amount, "manual", 0L, null, null, transactionId)
            invoice.copy(allocations = invoice.allocations + allocation, amountPaid = invoice.amountPaid + amount, balance = invoice.balance - amount)
        }
    }

    override suspend fun unallocate(id: String, allocationId: String): InvoicesResult<Invoice> {
        unallocated += id to allocationId
        writeFailure?.let { return it }
        return replace(id) { invoice ->
            val gone = invoice.allocations.firstOrNull { it.id == allocationId } ?: return@replace invoice
            invoice.copy(allocations = invoice.allocations - gone, amountPaid = invoice.amountPaid - gone.amount, balance = invoice.balance + gone.amount)
        }
    }

    override suspend fun deduct(id: String, deduction: DeductionInput): InvoicesResult<Invoice> {
        deductions += id to deduction
        (deductFailure ?: writeFailure)?.let { return it }
        return replace(id) { invoice ->
            val row = InvoiceDeduction("ded-${deductions.size}", deduction.kind.wireName, deduction.amount, deduction.taxKind, deduction.note, 0L)
            invoice.copy(deductions = invoice.deductions + row, amountDeducted = invoice.amountDeducted + deduction.amount, balance = invoice.balance - deduction.amount)
        }
    }

    override suspend fun removeDeduction(id: String, deductionId: String): InvoicesResult<Invoice> {
        removedDeductions += id to deductionId
        writeFailure?.let { return it }
        return replace(id) { invoice ->
            val gone = invoice.deductions.firstOrNull { it.id == deductionId } ?: return@replace invoice
            invoice.copy(deductions = invoice.deductions - gone, amountDeducted = invoice.amountDeducted - gone.amount, balance = invoice.balance + gone.amount)
        }
    }

    override suspend fun attachments(id: String): InvoicesResult<List<InvoiceAttachment>> =
        readFailure ?: InvoicesResult.Success(attachments[id].orEmpty().sortedByDescending { it.isPrimary })

    override suspend fun uploadAttachment(
        id: String,
        filename: String,
        contentType: String,
        bytes: ByteArray,
        details: AttachmentDetails,
    ): InvoicesResult<InvoiceAttachment> {
        uploads += Upload(filename, contentType, bytes, details)
        writeFailure?.let { return it }
        val attachment = attachment("att-${uploads.size}", filename, contentType, details)
        val list = attachments.getOrPut(id) { mutableListOf() }
        if (details.isPrimary) list.replaceAll { it.copy(isPrimary = false) }
        list += attachment
        attachmentBytes[attachment.id] = bytes
        return InvoicesResult.Success(attachment)
    }

    override suspend fun updateAttachment(id: String, attachmentId: String, details: AttachmentDetails): InvoicesResult<InvoiceAttachment> {
        attachmentUpdates += attachmentId to details
        writeFailure?.let { return it }
        val list = attachments[id] ?: return InvoicesResult.Failure(InvoicesError.REJECTED)
        val index = list.indexOfFirst { it.id == attachmentId }.takeIf { it >= 0 } ?: return InvoicesResult.Failure(InvoicesError.REJECTED)
        if (details.isPrimary) list.replaceAll { it.copy(isPrimary = false) }
        val updated = list[index].copy(kind = details.kind, isPrimary = details.isPrimary, documentNumber = details.documentNumber, issuedOn = details.issuedOn)
        list[index] = updated
        return InvoicesResult.Success(updated)
    }

    override suspend fun deleteAttachment(id: String, attachmentId: String): InvoicesResult<Unit> {
        deletedAttachments += attachmentId
        writeFailure?.let { return it }
        attachments[id]?.removeAll { it.id == attachmentId }
        return InvoicesResult.Success(Unit)
    }

    override suspend fun downloadAttachment(id: String, attachmentId: String, limit: Long): InvoicesResult<ByteArray> {
        downloadLimits += limit
        readFailure?.let { return it }
        val bytes = attachmentBytes[attachmentId] ?: return InvoicesResult.Failure(InvoicesError.REJECTED)
        return if (bytes.size > limit) InvoicesResult.Failure(InvoicesError.TOO_LARGE) else InvoicesResult.Success(bytes)
    }

    override suspend fun updateSettings(update: InvoiceSettingsUpdate): InvoicesResult<InvoiceSettings> {
        settingsUpdates += update
        writeFailure?.let { return it }
        settings = settings.copy(
            preset = update.preset,
            documentRequired = update.documentRequired,
            issuesOnCreate = update.issuesOnCreate,
            taxFields = update.taxFields,
            paymentTermsDays = update.paymentTermsDays,
            numberPrefix = update.numberPrefix,
            series = update.series,
            issuerDisplayName = update.issuerDisplayName,
            footerNote = update.footerNote,
            paymentDetails = update.paymentDetails,
            accentColor = update.accentColor,
        )
        return InvoicesResult.Success(settings)
    }

    override suspend fun issuer(): InvoicesResult<IssuerProfile> = readFailure ?: InvoicesResult.Success(issuer)

    override suspend fun updateIssuer(profile: IssuerProfile): InvoicesResult<IssuerProfile> {
        issuerUpdates += profile
        writeFailure?.let { return it }
        issuer = profile.copy(taxJurisdiction = issuer.taxJurisdiction)
        return InvoicesResult.Success(issuer)
    }

    override suspend fun uploadLogo(filename: String, contentType: String, bytes: ByteArray): InvoicesResult<InvoiceSettings> {
        logoUploads += Upload(filename, contentType, bytes, null)
        writeFailure?.let { return it }
        settings = settings.copy(logoId = "logo-${logoUploads.size}")
        return InvoicesResult.Success(settings)
    }

    override suspend fun removeLogo(): InvoicesResult<InvoiceSettings> {
        logoRemovals++
        writeFailure?.let { return it }
        settings = settings.copy(logoId = null)
        return InvoicesResult.Success(settings)
    }

    override suspend fun logo(logoId: String): InvoicesResult<ByteArray> = readFailure ?: InvoicesResult.Success(logoBytes)

    private fun replace(id: String, change: (Invoice) -> Invoice): InvoicesResult<Invoice> {
        val index = invoices.indexOfFirst { it.id == id }
        if (index < 0) return InvoicesResult.Failure(InvoicesError.NOT_FOUND)
        return InvoicesResult.Success(change(invoices[index]).also { invoices[index] = it })
    }

    companion object {
        /** The start of a real PDF. */
        val PDF_BYTES = "%PDF-1.7\n%test\n".toByteArray()

        /** PNG's signature and a little more. */
        val PNG_BYTES = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)

        /** A document as Securo lists it. */
        fun attachment(
            id: String,
            filename: String = "bill.pdf",
            contentType: String = "application/pdf",
            details: AttachmentDetails = AttachmentDetails(),
        ) = InvoiceAttachment(
            id = id,
            kind = details.kind,
            isPrimary = details.isPrimary,
            documentNumber = details.documentNumber,
            issuedOn = details.issuedOn,
            filename = filename,
            contentType = contentType,
            size = 1_000,
            createdOn = LocalDate(2026, 10, 2),
        )

        /** A transaction Securo would offer to pay an invoice. */
        fun candidate(id: String, amount: String, currency: String? = "USD", links: List<InvoiceLink> = emptyList()) =
            PaymentCandidate(id, "Payment $id", LocalDate(2026, 10, 5), BigDecimal(amount), currency, links)

        val emptySummary = InvoiceSummary(
            outstanding = BigDecimal.ZERO,
            overdueAmount = BigDecimal.ZERO,
            overdueCount = 0,
            receivedThisMonth = BigDecimal.ZERO,
            buckets = AgingBuckets(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO),
        )

        /** An invoice with sensible defaults for tests: issued (open) unless [status] says otherwise. */
        fun invoice(
            id: String,
            status: InvoiceStatus = InvoiceStatus.OPEN,
            state: InvoiceState = when (status) {
                InvoiceStatus.DRAFT -> InvoiceState.DRAFT
                InvoiceStatus.OPEN -> InvoiceState.OPEN
                InvoiceStatus.VOID -> InvoiceState.VOID
                InvoiceStatus.UNCOLLECTIBLE -> InvoiceState.UNCOLLECTIBLE
            },
            total: BigDecimal = BigDecimal("100.00"),
            direction: InvoiceDirection = InvoiceDirection.RECEIVABLE,
            number: Int? = if (status == InvoiceStatus.DRAFT) null else 1,
            issueDate: LocalDate = LocalDate(2026, 10, 1),
            payeeName: String? = "ACME",
            shareUrl: String? = null,
            isImported: Boolean = false,
        ) = Invoice(
            id = id,
            payeeId = payeeName?.let { "payee-1" },
            payeeName = payeeName,
            direction = direction,
            isImported = isImported,
            number = number,
            series = null,
            externalNumber = null,
            issuedPrefix = if (number != null) "INV-" else null,
            status = status,
            state = state,
            issueDate = issueDate,
            dueDate = LocalDate(2026, 10, 31),
            currency = "USD",
            subtotal = total,
            discount = BigDecimal.ZERO,
            taxTotal = BigDecimal.ZERO,
            total = total,
            amountPaid = BigDecimal.ZERO,
            amountDeducted = BigDecimal.ZERO,
            balance = total,
            daysOverdue = 0,
            nextDueDate = LocalDate(2026, 10, 31),
            notes = null,
            internalNotes = null,
            shareUrl = shareUrl,
            scheduleName = null,
        )
    }
}
