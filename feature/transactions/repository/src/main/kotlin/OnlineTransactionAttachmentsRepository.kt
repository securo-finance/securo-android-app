package com.usesecuro.feature.transactions.repository

import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.transactions.data.remote.TransactionsRemoteDataSource
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachment
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import javax.inject.Inject
import javax.inject.Singleton

/** Straight to Securo; a change also requests a sync so the row's attachment count follows. */
@Singleton
internal class OnlineTransactionAttachmentsRepository @Inject constructor(
    private val remote: TransactionsRemoteDataSource,
    private val syncRequester: SyncRequester,
) : TransactionAttachmentsRepository {

    @Volatile private var cachedRules: AttachmentRules? = null

    override suspend fun rules(): AttachmentRules = cachedRules
        ?: (remote.attachmentRules() as? TransactionsResult.Success)?.value?.also { cachedRules = it }
        ?: AttachmentRules.Defaults

    override suspend fun list(transactionId: String): TransactionsResult<List<TransactionAttachment>> = remote.attachments(transactionId)

    override suspend fun upload(transactionId: String, filename: String, contentType: String, bytes: ByteArray): TransactionsResult<TransactionAttachment> =
        remote.uploadAttachment(transactionId, filename, contentType, bytes).alsoChanged()

    override suspend fun download(transactionId: String, attachmentId: String): TransactionsResult<ByteArray> =
        remote.downloadAttachment(transactionId, attachmentId, limit = rules().maxFileSizeBytes)

    override suspend fun rename(transactionId: String, attachmentId: String, filename: String): TransactionsResult<TransactionAttachment> =
        remote.renameAttachment(transactionId, attachmentId, filename)

    override suspend fun delete(transactionId: String, attachmentId: String): TransactionsResult<Unit> =
        remote.deleteAttachment(transactionId, attachmentId).alsoChanged()

    private fun <T> TransactionsResult<T>.alsoChanged(): TransactionsResult<T> = also {
        if (it is TransactionsResult.Success) syncRequester.requestSync()
    }
}
