package com.usesecuro.feature.documentai.repositoryapi

import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.model.Money
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/**
 * Securo 0.22's document-AI capability for a workspace: whether receipts and statements can be read
 * by the configured LLM connection, and its limits. [canUse] gates the reading actions.
 */
data class DocumentAiStatus(
    val enabled: Boolean,
    val configured: Boolean,
    /** The chosen connection's name, for a hint; `null` when none is set. */
    val connectionName: String?,
    /** The connection can read images (photos, scans), not only text PDFs. */
    val canReadImages: Boolean,
    val maxFileSizeBytes: Long,
    val maxPages: Int,
) {
    /** The workspace can read documents: the action is offered. */
    val canUse: Boolean get() = enabled && configured

    companion object {
        /** What the app assumes when the server can't be reached: the action stays hidden. */
        val Unavailable = DocumentAiStatus(
            enabled = false,
            configured = false,
            connectionName = null,
            canReadImages = false,
            maxFileSizeBytes = DEFAULT_MAX_FILE_SIZE_MB * BYTES_PER_MB,
            maxPages = 0,
        )

        private const val DEFAULT_MAX_FILE_SIZE_MB = 10L
    }
}

/** Where a read has got to: the server reads the document on its own (asynchronously). */
enum class ExtractionStatus { PENDING, PROCESSING, DONE, FAILED }

/** The fields the model read from a receipt, used to prefill a new transaction. */
data class ReceiptFields(
    val amount: BigDecimal?,
    val currency: String?,
    val date: LocalDate?,
    val description: String?,
)

/** An existing transaction the receipt looks like (same amount and date), offered to attach it to. */
data class ReceiptMatch(
    val transactionId: String,
    val date: LocalDate?,
    val description: String,
    val amount: Money?,
    /** Money coming in; otherwise an expense. */
    val isCredit: Boolean,
    val accountId: String,
    val accountName: String,
    val attachmentCount: Int,
)

/** A receipt the server read: its fields, the transactions it matched, and the server's suggestions. */
data class ReceiptExtraction(
    val id: String,
    val status: ExtractionStatus,
    val filename: String,
    /** A short machine code when it failed (e.g. `vision_required`, `not_configured`). */
    val errorCode: String?,
    /** The server's message when it failed. */
    val error: String?,
    /** Read from the photo or the PDF's pages, rather than the PDF's own text. */
    val readByVision: Boolean,
    val fields: ReceiptFields,
    val matches: List<ReceiptMatch>,
    val suggestedCategoryId: String?,
    val suggestedAccountId: String?,
    /** Set once the receipt has been attached to, or made into, a transaction. */
    val transactionId: String?,
    val attached: Boolean,
)

/** The fields for a new transaction made from a receipt (the user reviews them first). */
data class ReceiptTransactionDraft(
    val accountId: String,
    val amount: BigDecimal,
    val currency: String?,
    val date: LocalDate,
    val description: String,
    val isCredit: Boolean,
    val categoryId: String?,
)

/** One transaction the model read from a statement (Securo's `TransactionImport`, ready to import). */
data class StatementRow(
    val description: String,
    /** Always positive; [isCredit] says which way the money went. */
    val amount: BigDecimal,
    val date: LocalDate,
    /** Money coming in; otherwise it left the account. */
    val isCredit: Boolean,
    val currency: String?,
    val fxRate: BigDecimal?,
    val externalId: String?,
    val payeeRaw: String?,
    val categoryName: String?,
    val suggestedCategoryId: String?,
    val suggestedCategoryName: String?,
    val notes: String?,
)

/** A statement the server read into rows, with its account hint; the app reviews and imports them. */
data class StatementExtraction(
    val id: String,
    val status: ExtractionStatus,
    val filename: String,
    val errorCode: String?,
    val error: String?,
    val readByVision: Boolean,
    val rows: List<StatementRow>,
    val suggestedAccountId: String?,
    /** How many rows the model couldn't read, and whether it stopped before the end. */
    val dropped: Int,
    val truncated: Boolean,
)

/** An LLM connection the workspace owner can point document reading at (Securo's `/api/agents`). */
data class LlmConnection(
    val id: String,
    val name: String,
    /** "openai", "anthropic", "ollama", "openai_compatible". */
    val kind: String,
    val defaultModel: String?,
    val isDefault: Boolean,
    val hasApiKey: Boolean,
)

/** The workspace's document-reading settings: which connection and model, and how it uses images. */
data class DocumentAiSettings(
    val connectionId: String?,
    val model: String?,
    /** "auto" (let the server decide), "yes" (always send images) or "no" (text only). */
    val vision: String = DEFAULT_VISION,
) {
    companion object {
        const val DEFAULT_VISION = "auto"

        /** The choices offered for [vision]. */
        val VisionModes = listOf("auto", "yes", "no")
    }
}

/** The owner-only settings behind document reading; separate from the reading actions themselves. */
interface DocumentAiSettingsRepository {
    /** The LLM connections the workspace can use. */
    suspend fun connections(): DocumentAiResult<List<LlmConnection>>

    /** The workspace's current document-reading settings. */
    suspend fun settings(): DocumentAiResult<DocumentAiSettings>

    /** Points document reading at a connection (and model, vision); returns the saved settings. */
    suspend fun saveSettings(settings: DocumentAiSettings): DocumentAiResult<DocumentAiSettings>

    /** Clears the settings, turning document reading off for the workspace. */
    suspend fun resetSettings(): DocumentAiResult<Unit>
}

/** A document-AI call's outcome; mirrors the other repositories' result type. */
sealed interface DocumentAiResult<out T> {
    data class Success<T>(val value: T) : DocumentAiResult<T>
    data class Failure(val error: DocumentAiError, val detail: String? = null) : DocumentAiResult<Nothing>
}

/** Why a document-AI call failed. */
enum class DocumentAiError { OFFLINE, UNTRUSTED_CERTIFICATE, READ_ONLY, NOT_FOUND, REJECTED, TOO_LARGE, SERVER_ERROR }

/**
 * Reads receipts and statements through Securo's document-AI. Online only, like attachments: the
 * server reads the file with its LLM connection and the app shows the result.
 */
interface DocumentAiRepository {
    /** Whether this workspace can read documents; [DocumentAiStatus.Unavailable] when offline. */
    suspend fun status(): DocumentAiStatus

    /** Uploads a receipt and waits for the server to read it (polls until done or failed). */
    suspend fun readReceipt(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<ReceiptExtraction>

    /** Attaches the read receipt file to one of its matched transactions. */
    suspend fun attachReceipt(
        extractionId: String,
        transactionId: String,
    ): DocumentAiResult<ReceiptExtraction>

    /** Creates a new transaction from the receipt; returns its id. */
    suspend fun createTransaction(
        extractionId: String,
        draft: ReceiptTransactionDraft,
    ): DocumentAiResult<String>

    /** Uploads a bank statement and waits for the server to read it into import rows. */
    suspend fun readStatement(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<StatementExtraction>

    /** Drops a read the user didn't use (best effort; failures are ignored). */
    suspend fun discard(extractionId: String)
}
