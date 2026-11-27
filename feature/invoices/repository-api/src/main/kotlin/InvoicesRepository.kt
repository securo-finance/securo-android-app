package com.usesecuro.feature.invoices.repositoryapi

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.math.BigDecimal

enum class InvoicesError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,

    /** A viewer: Securo refuses every change. */
    READ_ONLY,

    /** The workspace has no invoicing (Securo answers 404 when the module is off, or too old to have it). */
    NOT_AVAILABLE,

    /** The invoice is gone (deleted elsewhere). */
    NOT_FOUND,

    /** Securo refused: a ledger rule ([InvoicesResult.Failure.code]) or invalid input; the message says why. */
    REJECTED,

    /** The document is larger than the app reads. */
    TOO_LARGE,
}

sealed interface InvoicesResult<out T> {
    data class Success<T>(val value: T) : InvoicesResult<T>

    /**
     * [code] is the ledger rule Securo broke (`not_a_draft`, `empty_total`, ...), which the app
     * words itself; [message] is Securo's own text, made safe, for codes the app doesn't know.
     */
    data class Failure(val error: InvoicesError, val code: String? = null, val message: String? = null) : InvoicesResult<Nothing>
}

/** Most an invoice's PDF (or filed document) may be when downloaded. */
const val INVOICE_DOCUMENT_LIMIT_BYTES: Long = 20L * 1024 * 1024

/**
 * Securo's invoicing (business workspaces), online only and kept in memory: Securo derives the
 * states, balances and numbers, so nothing is cached on the device. Nothing here writes to a
 * table, so the calls aren't tracked as sync activity.
 */
interface InvoicesRepository {
    suspend fun settings(): InvoicesResult<InvoiceSettings>

    suspend fun summary(direction: InvoiceDirection): InvoicesResult<InvoiceSummary>

    /** Years with invoices and the chips' counts, for [year] (`null`: every year). */
    suspend fun facets(direction: InvoiceDirection, year: Int?): InvoicesResult<InvoiceFacets>

    /** A page of invoices, newest first, from [offset]: Securo's pages of [limit], filtered by [filter]. */
    suspend fun list(direction: InvoiceDirection, filter: InvoiceFilter, year: Int?, offset: Int, limit: Int = PAGE_SIZE): InvoicesResult<InvoicePage>

    suspend fun invoice(id: String): InvoicesResult<Invoice>

    /** Creates it as a draft when [asDraft], else as the workspace's settings say (issued right away, or a draft). */
    suspend fun create(draft: InvoiceDraft, asDraft: Boolean): InvoicesResult<Invoice>

    /** Replaces a draft's content. */
    suspend fun updateDraft(id: String, draft: InvoiceDraft): InvoicesResult<Invoice>

    /** The notes, the only thing an issued invoice can still change. Blank clears them. */
    suspend fun updateNotes(id: String, notes: String, internalNotes: String): InvoicesResult<Invoice>

    /** Deletes a draft (an issued invoice is voided instead). */
    suspend fun delete(id: String): InvoicesResult<Unit>

    suspend fun transition(id: String, transition: InvoiceTransition): InvoicesResult<Invoice>

    /** The document's bytes, at most [INVOICE_DOCUMENT_LIMIT_BYTES]; not checked: callers sniff them. */
    suspend fun download(id: String, document: InvoiceDocument): InvoicesResult<ByteArray>

    /** Makes (or returns) the public link; the absolute URL on the configured server. */
    suspend fun share(id: String): InvoicesResult<String>

    suspend fun revokeShare(id: String): InvoicesResult<Unit>

    /**
     * Transactions that could pay an invoice of [direction] (money in for one to collect, money
     * out for a bill), Securo's latest [CANDIDATE_LIMIT], with what they already paid. Read from
     * the server: only it knows the links, and allocations need the server's ids.
     */
    suspend fun paymentCandidates(direction: InvoiceDirection): InvoicesResult<List<PaymentCandidate>>

    /** Records [amount] of [transactionId] against the invoice; the updated invoice. */
    suspend fun allocate(id: String, transactionId: String, amount: BigDecimal): InvoicesResult<Invoice>

    /** Unlinks a payment (the transaction stays). */
    suspend fun unallocate(id: String, allocationId: String): InvoicesResult<Invoice>

    suspend fun deduct(id: String, deduction: DeductionInput): InvoicesResult<Invoice>

    suspend fun removeDeduction(id: String, deductionId: String): InvoicesResult<Invoice>

    /** The invoice's filed documents, the primary one first. */
    suspend fun attachments(id: String): InvoicesResult<List<InvoiceAttachment>>

    /** Uploads a checked file; [contentType] from its sniffed kind. */
    suspend fun uploadAttachment(id: String, filename: String, contentType: String, bytes: ByteArray, details: AttachmentDetails): InvoicesResult<InvoiceAttachment>

    suspend fun updateAttachment(id: String, attachmentId: String, details: AttachmentDetails): InvoicesResult<InvoiceAttachment>

    suspend fun deleteAttachment(id: String, attachmentId: String): InvoicesResult<Unit>

    /** A document's bytes, at most [limit]; not checked: callers sniff them. */
    suspend fun downloadAttachment(id: String, attachmentId: String, limit: Long): InvoicesResult<ByteArray>

    /** Saves every editable setting at once; the settings as Securo now has them. */
    suspend fun updateSettings(update: InvoiceSettingsUpdate): InvoicesResult<InvoiceSettings>

    suspend fun issuer(): InvoicesResult<IssuerProfile>

    /** Saves the legal name, address and tax registrations ([IssuerProfile.taxIds] replaces the whole set). */
    suspend fun updateIssuer(profile: IssuerProfile): InvoicesResult<IssuerProfile>

    /** Uploads a checked image as the workspace's logo; the settings with its new id. */
    suspend fun uploadLogo(filename: String, contentType: String, bytes: ByteArray): InvoicesResult<InvoiceSettings>

    suspend fun removeLogo(): InvoicesResult<InvoiceSettings>

    /** The logo's bytes, at most [LOGO_DOWNLOAD_LIMIT_BYTES]; not checked: callers sniff them. */
    suspend fun logo(logoId: String): InvoicesResult<ByteArray>

    companion object {
        /** Transactions offered when recording a payment, like the web. */
        const val CANDIDATE_LIMIT = 50

        /** Invoices asked for at a time. */
        const val PAGE_SIZE = 50
    }
}

/** The due date Securo gives when none is sent: the issue date plus the payment terms. */
fun InvoiceSettings.defaultDueDate(issueDate: LocalDate): LocalDate = issueDate.plus(paymentTermsDays, DateTimeUnit.DAY)
