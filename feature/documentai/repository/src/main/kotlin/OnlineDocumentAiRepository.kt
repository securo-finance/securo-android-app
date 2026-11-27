package com.usesecuro.feature.documentai.repository

import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.documentai.data.remote.DocumentAiRemoteDataSource
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiResult
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettings
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettingsRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiStatus
import com.usesecuro.feature.documentai.repositoryapi.LlmConnection
import com.usesecuro.feature.documentai.repositoryapi.ReceiptExtraction
import com.usesecuro.feature.documentai.repositoryapi.ReceiptTransactionDraft
import com.usesecuro.feature.documentai.repositoryapi.StatementExtraction
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Securo's document-AI, straight to the server like attachments. Attaching or creating a
 * transaction also requests a sync so the row shows up (or its attachment count updates) locally.
 */
@Singleton
internal class OnlineDocumentAiRepository @Inject constructor(
    private val remote: DocumentAiRemoteDataSource,
    private val syncRequester: SyncRequester,
) : DocumentAiRepository, DocumentAiSettingsRepository {

    // The owner rarely changes the connection; a configured status is kept for the session.
    @Volatile private var cachedStatus: DocumentAiStatus? = null

    override suspend fun status(): DocumentAiStatus = cachedStatus
        ?: remote.status().also { if (it.configured) cachedStatus = it }

    override suspend fun connections(): DocumentAiResult<List<LlmConnection>> = remote.connections()

    override suspend fun settings(): DocumentAiResult<DocumentAiSettings> = remote.settings()

    override suspend fun saveSettings(settings: DocumentAiSettings): DocumentAiResult<DocumentAiSettings> =
        remote.saveSettings(settings).also { if (it is DocumentAiResult.Success) cachedStatus = null }

    override suspend fun resetSettings(): DocumentAiResult<Unit> =
        remote.resetSettings().also { if (it is DocumentAiResult.Success) cachedStatus = null }

    override suspend fun readReceipt(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<ReceiptExtraction> = remote.readReceipt(filename, contentType, bytes)

    override suspend fun attachReceipt(
        extractionId: String,
        transactionId: String,
    ): DocumentAiResult<ReceiptExtraction> =
        remote.attachReceipt(extractionId, transactionId).alsoChanged()

    override suspend fun createTransaction(
        extractionId: String,
        draft: ReceiptTransactionDraft,
    ): DocumentAiResult<String> = remote.createTransaction(extractionId, draft).alsoChanged()

    override suspend fun readStatement(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<StatementExtraction> = remote.readStatement(filename, contentType, bytes)

    override suspend fun discard(extractionId: String) = remote.discard(extractionId)

    private fun <T> DocumentAiResult<T>.alsoChanged(): DocumentAiResult<T> = also {
        if (it is DocumentAiResult.Success) syncRequester.requestSync()
    }
}
