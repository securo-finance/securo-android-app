package com.usesecuro.feature.transactions.testing

import com.usesecuro.feature.transactions.repositoryapi.AttachmentQueue
import com.usesecuro.feature.transactions.repositoryapi.QueueResult
import com.usesecuro.feature.transactions.repositoryapi.QueuedAttachment
import com.usesecuro.feature.transactions.repositoryapi.RefusedAttachment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Drafts and queued files in memory. [drafts] are kept but not tied yet; [queued] by transaction;
 * [discarded] the drafts let go; [refusals] what [takeRefusals] hands out once; [notKept] makes the
 * next keep fail (`true`: the device is full); [holdKeeps] holds drafts being kept until completed.
 */
class FakeAttachmentQueue : AttachmentQueue {
    val drafts = mutableMapOf<String, ByteArray>()
    val queued = MutableStateFlow<Map<String, List<QueuedAttachment>>>(emptyMap())
    val discarded = mutableListOf<String>()
    val refusals = mutableMapOf<String, List<RefusedAttachment>>()
    var notKept: Boolean? = null
    var holdKeeps: CompletableDeferred<Unit>? = null
    private var nextId = 1

    override suspend fun addDraft(filename: String, contentType: String, bytes: ByteArray): QueueResult {
        holdKeeps?.await()
        return keep(filename, contentType, bytes) { drafts[it.id] = bytes }
    }

    override fun discardDrafts(ids: Collection<String>) {
        discarded += ids
        ids.forEach { drafts -= it }
    }

    override suspend fun attachDrafts(transactionId: String, drafts: List<QueuedAttachment>) {
        val kept = drafts.filter { this.drafts.remove(it.id) != null }
        queued.value = queued.value + (transactionId to queued.value[transactionId].orEmpty() + kept)
    }

    override suspend fun add(transactionId: String, filename: String, contentType: String, bytes: ByteArray): QueueResult =
        keep(filename, contentType, bytes) { queued.value = queued.value + (transactionId to queued.value[transactionId].orEmpty() + it) }

    override fun observe(transactionId: String): Flow<List<QueuedAttachment>> = queued.map { it[transactionId].orEmpty() }

    override suspend fun remove(id: String) {
        queued.value = queued.value.mapValues { (_, files) -> files.filterNot { it.id == id } }
    }

    override suspend fun takeRefusals(transactionId: String): List<RefusedAttachment> = refusals.remove(transactionId).orEmpty()

    private fun keep(filename: String, contentType: String, bytes: ByteArray, store: (QueuedAttachment) -> Unit): QueueResult {
        notKept?.let { noSpace ->
            notKept = null
            return QueueResult.NotKept(noSpace)
        }
        val attachment = QueuedAttachment("queued-${nextId++}", filename, contentType, bytes.size.toLong())
        store(attachment)
        return QueueResult.Queued(attachment)
    }
}
