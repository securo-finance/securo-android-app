package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.feature.documentai.repositoryapi.DocumentAiStatus
import com.usesecuro.feature.documentai.repositoryapi.ReceiptExtraction

/** An account the receipt can be booked to (the create path's picker). */
internal data class ReceiptAccount(val id: String, val name: String, val currency: String)

/** The "Read receipt" flow's state: whether it's offered, the read in progress, and its result. */
internal data class ReceiptReaderUiState(
    val status: DocumentAiStatus = DocumentAiStatus.Unavailable,
    val accounts: List<ReceiptAccount> = emptyList(),
    /** The server is reading the uploaded file. */
    val reading: Boolean = false,
    /** Attaching or creating from the read. */
    val working: Boolean = false,
    /** The read result, shown in the sheet; `null` when there's nothing to show. */
    val result: ReceiptExtraction? = null,
    /** A refused file or a failed call, as a string resource. */
    val errorRes: Int? = null,
    /** A one-shot toast after attaching or creating. */
    val doneRes: Int? = null,
    /** The transaction just made from the receipt, if any. */
    val createdTransactionId: String? = null,
) {
    /** The workspace can read receipts: the action is offered. */
    val canUse: Boolean get() = status.canUse
}

private val RECEIPT_IMAGE_EXTENSIONS = listOf("jpg", "jpeg", "png", "webp", "gif", "heic")
private const val PDF_EXTENSION = "pdf"

/** Images (when the connection reads them) and PDFs; only PDFs for a text-only connection. */
internal fun receiptExtensions(canReadImages: Boolean): List<String> =
    if (canReadImages) RECEIPT_IMAGE_EXTENSIONS + PDF_EXTENSION else listOf(PDF_EXTENSION)
