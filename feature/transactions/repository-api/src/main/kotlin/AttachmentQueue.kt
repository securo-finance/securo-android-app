package com.usesecuro.feature.transactions.repositoryapi

import kotlinx.coroutines.flow.Flow

/** A file kept encrypted on the device until Securo has its transaction (or takes the file). */
data class QueuedAttachment(
    val id: String,
    /** Safe to show (already through `safeFileName`). */
    val filename: String,
    val contentType: String,
    /** Bytes. */
    val size: Long,
) {
    val isImage: Boolean get() = contentType.startsWith("image/")
    val isPdf: Boolean get() = contentType == "application/pdf"
}

/** Why a queued file never reached Securo. */
enum class AttachmentRefusal {
    /** Securo refused it (type, size, too many files, view-only); [RefusedAttachment.detail] has its words. */
    REFUSED,

    /** The copy kept on the device couldn't be read back (its key is gone, or it was changed). */
    LOST,
}

/** A queued file dropped for good; the transaction form tells the user once. */
data class RefusedAttachment(val filename: String, val reason: AttachmentRefusal, val detail: String?)

/** Keeping a picked file on the device: queued, or why not. */
sealed interface QueueResult {
    data class Queued(val attachment: QueuedAttachment) : QueueResult

    /** Nothing was kept; [noSpace] when the device is full. */
    data class NotKept(val noSpace: Boolean) : QueueResult
}

/**
 * Attachments for transactions Securo doesn't have yet (spec, offline-first): a new transaction's
 * files are drafts until the form is saved, then queued on it; a saved transaction not sent yet
 * queues them directly. The sync uploads them once the transaction has its server id (an
 * installment series' first installment, a transfer's money-out side), then deletes the copies.
 * Files are per workspace: they go with the transaction, the workspace's cache and the session.
 */
interface AttachmentQueue {
    /** Keeps a picked file for a form not saved yet; nothing ties it to a transaction until [attachDrafts]. */
    suspend fun addDraft(filename: String, contentType: String, bytes: ByteArray): QueueResult

    /** The form was left without saving: its drafts go (in the background, so it works from `onCleared`). */
    fun discardDrafts(ids: Collection<String>)

    /** The form was saved as [transactionId] (in the active workspace): its drafts are queued on it. */
    suspend fun attachDrafts(transactionId: String, drafts: List<QueuedAttachment>)

    /** Queues a picked file on [transactionId], saved but not on Securo yet (its server id once a push swapped it); not kept when it is gone. */
    suspend fun add(transactionId: String, filename: String, contentType: String, bytes: ByteArray): QueueResult

    /** The files waiting to upload to [transactionId]. */
    fun observe(transactionId: String): Flow<List<QueuedAttachment>>

    /** Takes a queued file back before it uploads. */
    suspend fun remove(id: String)

    /** Files Securo refused for [transactionId]; each is returned once, then forgotten. */
    suspend fun takeRefusals(transactionId: String): List<RefusedAttachment>
}
