package com.usesecuro.feature.documentai.testing

import com.usesecuro.feature.documentai.repositoryapi.DocumentAiError
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiResult
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettings
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettingsRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiStatus
import com.usesecuro.feature.documentai.repositoryapi.LlmConnection
import com.usesecuro.feature.documentai.repositoryapi.ExtractionStatus
import com.usesecuro.feature.documentai.repositoryapi.ReceiptExtraction
import com.usesecuro.feature.documentai.repositoryapi.ReceiptFields
import com.usesecuro.feature.documentai.repositoryapi.ReceiptTransactionDraft
import com.usesecuro.feature.documentai.repositoryapi.StatementExtraction
import kotlinx.coroutines.CompletableDeferred

/** Reads whatever [nextRead] is set to; [failNext] makes the next call fail. */
class FakeDocumentAiRepository : DocumentAiRepository, DocumentAiSettingsRepository {
    var status: DocumentAiStatus = DocumentAiStatus(
        enabled = true,
        configured = true,
        connectionName = "Test LLM",
        canReadImages = true,
        maxFileSizeBytes = 10L * 1024 * 1024,
        maxPages = 20,
    )
    var nextRead: ReceiptExtraction = ReceiptExtraction(
        id = "ext-1",
        status = ExtractionStatus.DONE,
        filename = "receipt.jpg",
        errorCode = null,
        error = null,
        readByVision = true,
        fields = ReceiptFields(null, null, null, null),
        matches = emptyList(),
        suggestedCategoryId = null,
        suggestedAccountId = null,
        transactionId = null,
        attached = false,
    )
    var nextStatement: StatementExtraction = StatementExtraction(
        id = "stmt-1",
        status = ExtractionStatus.DONE,
        filename = "statement.pdf",
        errorCode = null,
        error = null,
        readByVision = false,
        rows = emptyList(),
        suggestedAccountId = null,
        dropped = 0,
        truncated = false,
    )
    var connections: List<LlmConnection> = emptyList()
    var currentSettings: DocumentAiSettings = DocumentAiSettings(connectionId = null, model = null)
    val savedSettings = mutableListOf<DocumentAiSettings>()
    var resetCount = 0
    var failNext: DocumentAiError? = null
    val attached = mutableListOf<Pair<String, String>>()
    val created = mutableListOf<ReceiptTransactionDraft>()
    val discarded = mutableListOf<String>()

    /** When set, a receipt read waits for it: a slow server read, to test giving up on it. */
    var readGate: CompletableDeferred<Unit>? = null
    private var nextId = 1

    override suspend fun status(): DocumentAiStatus = status

    override suspend fun readReceipt(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<ReceiptExtraction> {
        readGate?.await()
        return result { nextRead }
    }

    override suspend fun attachReceipt(
        extractionId: String,
        transactionId: String,
    ): DocumentAiResult<ReceiptExtraction> = result {
        attached += extractionId to transactionId
        nextRead.copy(transactionId = transactionId, attached = true)
    }

    override suspend fun createTransaction(
        extractionId: String,
        draft: ReceiptTransactionDraft,
    ): DocumentAiResult<String> = result {
        created += draft
        "txn-${nextId++}"
    }

    override suspend fun readStatement(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<StatementExtraction> = result { nextStatement }

    override suspend fun discard(extractionId: String) {
        discarded += extractionId
    }

    override suspend fun connections(): DocumentAiResult<List<LlmConnection>> = result { connections }

    override suspend fun settings(): DocumentAiResult<DocumentAiSettings> = result { currentSettings }

    override suspend fun saveSettings(settings: DocumentAiSettings): DocumentAiResult<DocumentAiSettings> = result {
        savedSettings += settings
        currentSettings = settings
        settings
    }

    override suspend fun resetSettings(): DocumentAiResult<Unit> = result {
        resetCount++
        currentSettings = DocumentAiSettings(connectionId = null, model = null)
    }

    private fun <T> result(block: () -> T): DocumentAiResult<T> {
        val error = failNext
        failNext = null
        return if (error != null) DocumentAiResult.Failure(error) else DocumentAiResult.Success(block())
    }
}
