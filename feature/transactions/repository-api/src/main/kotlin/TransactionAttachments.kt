package com.usesecuro.feature.transactions.repositoryapi

import com.usesecuro.core.common.unit.BYTES_PER_MB
import kotlinx.datetime.LocalDate

/** A file attached to a transaction on Securo (a receipt, an invoice). */
data class TransactionAttachment(
    val id: String,
    /** With its extension; Securo keeps the extension when it's renamed. */
    val filename: String,
    val contentType: String,
    /** Bytes. */
    val size: Long,
    val createdOn: LocalDate,
) {
    val isImage: Boolean get() = contentType.startsWith("image/")
    val isPdf: Boolean get() = contentType == "application/pdf"
}

/** What the server accepts (`/api/settings/attachments`); each instance can change it. */
data class AttachmentRules(
    /** Lower case, without the dot. */
    val extensions: List<String>,
    val maxFileSizeBytes: Long,
    val maxPerTransaction: Int,
    /** Most documents an invoice may hold (invoicing shares these rules). */
    val maxPerInvoice: Int = DEFAULT_MAX_PER_INVOICE,
) {
    companion object {
        /** Securo's defaults, used until (or when) the server can't say. */
        val Defaults = AttachmentRules(listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "pdf"), DEFAULT_MAX_FILE_SIZE_MB * BYTES_PER_MB, 10)

        /** Securo's default `max_attachments_per_invoice`. */
        const val DEFAULT_MAX_PER_INVOICE = 20

        /** Securo's default upload limit, in megabytes. */
        private const val DEFAULT_MAX_FILE_SIZE_MB = 10L
    }
}

/**
 * Attachments of a synced transaction. Online only, like the web: files live on Securo and are
 * fetched when shown; nothing is kept on the device.
 */
interface TransactionAttachmentsRepository {
    /** The server's rules, or [AttachmentRules.Defaults] when it can't be reached. */
    suspend fun rules(): AttachmentRules

    suspend fun list(transactionId: String): TransactionsResult<List<TransactionAttachment>>

    suspend fun upload(transactionId: String, filename: String, contentType: String, bytes: ByteArray): TransactionsResult<TransactionAttachment>

    suspend fun download(transactionId: String, attachmentId: String): TransactionsResult<ByteArray>

    /** [filename] without extension is fine: Securo keeps the original one. */
    suspend fun rename(transactionId: String, attachmentId: String, filename: String): TransactionsResult<TransactionAttachment>

    suspend fun delete(transactionId: String, attachmentId: String): TransactionsResult<Unit>
}
