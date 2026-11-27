package com.usesecuro.feature.transactions.testing

import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachment
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import kotlinx.datetime.LocalDate

/** Keeps attachments per transaction in memory; [failNext] makes the next call fail. */
class FakeTransactionAttachmentsRepository : TransactionAttachmentsRepository {
    var rules: AttachmentRules = AttachmentRules.Defaults
    val attachments = mutableMapOf<String, MutableList<TransactionAttachment>>()
    val files = mutableMapOf<String, ByteArray>()
    var failNext: TransactionsError? = null
    private var nextId = 1

    override suspend fun rules(): AttachmentRules = rules

    override suspend fun list(transactionId: String): TransactionsResult<List<TransactionAttachment>> =
        result { attachments[transactionId].orEmpty().toList() }

    override suspend fun upload(transactionId: String, filename: String, contentType: String, bytes: ByteArray): TransactionsResult<TransactionAttachment> =
        result {
            val attachment = TransactionAttachment("att-${nextId++}", filename, contentType, bytes.size.toLong(), LocalDate(2026, 10, 1))
            attachments.getOrPut(transactionId) { mutableListOf() } += attachment
            files[attachment.id] = bytes
            attachment
        }

    override suspend fun download(transactionId: String, attachmentId: String): TransactionsResult<ByteArray> =
        result { files[attachmentId] ?: ByteArray(0) }

    override suspend fun rename(transactionId: String, attachmentId: String, filename: String): TransactionsResult<TransactionAttachment> = result {
        val list = attachments.getValue(transactionId)
        val index = list.indexOfFirst { it.id == attachmentId }
        val old = list[index]
        val extension = old.filename.substringAfterLast('.', "")
        list[index] = old.copy(filename = if (extension.isEmpty()) filename else "$filename.$extension")
        list[index]
    }

    override suspend fun delete(transactionId: String, attachmentId: String): TransactionsResult<Unit> = result {
        attachments[transactionId]?.removeAll { it.id == attachmentId }
    }

    private fun <T> result(block: () -> T): TransactionsResult<T> {
        val error = failNext
        failNext = null
        return if (error != null) TransactionsResult.Failure(error) else TransactionsResult.Success(block())
    }
}
