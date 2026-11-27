package com.usesecuro.feature.imports.repositoryapi

enum class ImportsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
    /** A viewer: Securo refuses imports and undos. */
    READ_ONLY,
    /** The workspace has the import module off, or the account or import is gone. */
    NOT_FOUND,
    /** Securo couldn't read the file or refused the request; the message says why. */
    REJECTED,
    /** The upload is larger than the server takes, or its answer larger than the app reads. */
    TOO_LARGE,
}

sealed interface ImportsResult<out T> {
    data class Success<T>(val value: T) : ImportsResult<T>

    data class Failure(val error: ImportsError, val message: String? = null) : ImportsResult<Nothing>
}

/** What Securo 0.22's document-AI read from a statement: the rows to review, and the account it suggests. */
data class AiStatementRead(
    val preview: StatementPreview,
    val suggestedAccountId: String?,
    /** Rows the model couldn't read, and whether it stopped before the end. */
    val dropped: Int,
    val truncated: Boolean,
)

/**
 * Securo's statement import, online only: Securo reads the file, so nothing about it is kept on
 * the device. An import or an undo changes transactions on the server, so a sync follows.
 */
interface StatementImportRepository {
    /** What Securo reads in [bytes] (a file named [fileName], whose extension picks the format). */
    suspend fun preview(bytes: ByteArray, fileName: String, options: StatementOptions = StatementOptions()): ImportsResult<StatementPreview>

    /** Whether this workspace can read statements with its LLM (Securo 0.22 document-AI). */
    suspend fun aiReadingAvailable(): Boolean

    /** Reads [bytes] with the LLM into import rows (statements the CSV parser can't read: PDFs, photos). */
    suspend fun readWithAi(bytes: ByteArray, fileName: String, contentType: String): ImportsResult<AiStatementRead>

    /** Creates the included rows' transactions in the account, then asks for a sync. */
    suspend fun import(request: StatementImport): ImportsResult<ImportOutcome>

    /** Past statement imports, newest first. */
    suspend fun history(): ImportsResult<List<ImportLog>>

    /** Deletes an import's transactions (and the import), then asks for a sync. */
    suspend fun undo(importId: String): ImportsResult<Unit>
}
