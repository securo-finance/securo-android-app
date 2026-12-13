package com.usesecuro.feature.transactions.repository

import com.usesecuro.core.common.network.di.ApplicationScope
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.files.EncryptedFileStore
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.safeFileName
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.transactions.data.local.QueuedAttachmentEntity
import com.usesecuro.feature.transactions.data.local.TransactionDao
import com.usesecuro.feature.transactions.data.local.TransactionEntity
import com.usesecuro.feature.transactions.data.remote.TransactionsRemoteDataSource
import com.usesecuro.feature.transactions.repositoryapi.AttachmentQueue
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRefusal
import com.usesecuro.feature.transactions.repositoryapi.QueueResult
import com.usesecuro.feature.transactions.repositoryapi.QueuedAttachment
import com.usesecuro.feature.transactions.repositoryapi.RefusedAttachment
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Attachments waiting for their transaction to reach Securo. Each file is kept encrypted in the
 * [EncryptedFileStore] folder of the workspace database its row lives in ([folder]: the pinned
 * one during a sync of another workspace, else the active one), so a forgotten workspace takes its
 * files along. [upload] runs inside the transactions push, after the rows went out.
 */
@Singleton
internal class OfflineAttachmentQueue @Inject constructor(
    private val dao: TransactionDao,
    private val store: EncryptedFileStore,
    private val remote: TransactionsRemoteDataSource,
    private val sessionManager: SessionManager,
    private val syncRequester: SyncRequester,
    private val clock: TransactionsClock,
    @ApplicationScope private val scope: CoroutineScope,
) : AttachmentQueue {

    /** Tying files to rows and deleting files without one never interleave. */
    private val mutex = Mutex()

    override suspend fun addDraft(filename: String, contentType: String, bytes: ByteArray): QueueResult {
        val id = store.newId()
        return when (val kept = store.put(EncryptedFileStore.DRAFTS, id, bytes.inputStream(), limit = bytes.size.toLong())) {
            is FileResult.Ok -> QueueResult.Queued(QueuedAttachment(id, safeFileName(filename, DEFAULT_NAME), contentType, kept.value))
            is FileResult.Failed -> QueueResult.NotKept(noSpace = kept.problem == FileProblem.NO_SPACE)
        }
    }

    override fun discardDrafts(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val drafts = ids.toList()
        scope.launch { drafts.forEach { store.delete(EncryptedFileStore.DRAFTS, it) } }
    }

    override suspend fun attachDrafts(transactionId: String, drafts: List<QueuedAttachment>) = mutex.withLock {
        val folder = folder()
        drafts.forEach { draft ->
            // A draft already gone ("Clear cached data" meanwhile) is simply not attached. The row
            // is read again with the write: a push may have swapped its id since the save.
            if (!store.move(draft.id, EncryptedFileStore.DRAFTS, folder)) return@forEach
            if (dao.queueAttachment(draft.toEntity(transactionId)) == null) store.delete(folder, draft.id)
        }
    }

    override suspend fun add(transactionId: String, filename: String, contentType: String, bytes: ByteArray): QueueResult = mutex.withLock {
        val folder = folder()
        val id = store.newId()
        when (val kept = store.put(folder, id, bytes.inputStream(), limit = bytes.size.toLong())) {
            is FileResult.Ok -> {
                val attachment = QueuedAttachment(id, safeFileName(filename, DEFAULT_NAME), contentType, kept.value)
                // Tied to the row as it is now (its server id if a push swapped it meanwhile).
                if (dao.queueAttachment(attachment.toEntity(transactionId)) != null) {
                    QueueResult.Queued(attachment)
                } else {
                    store.delete(folder, id)
                    QueueResult.NotKept(noSpace = false)
                }
            }
            is FileResult.Failed -> QueueResult.NotKept(noSpace = kept.problem == FileProblem.NO_SPACE)
        }
    }

    override fun observe(transactionId: String): Flow<List<QueuedAttachment>> =
        dao.observeQueuedAttachments(transactionId).map { rows -> rows.map { it.toModel() } }

    override suspend fun remove(id: String) = mutex.withLock {
        dao.deleteQueuedAttachment(id)
        store.delete(folder(), id)
    }

    override suspend fun takeRefusals(transactionId: String): List<RefusedAttachment> =
        dao.queuedAttachmentsOf(transactionId).filter { it.syncState == SyncState.CONFLICT }.map { row ->
            dao.deleteQueuedAttachment(row.id)
            RefusedAttachment(
                filename = row.filename,
                reason = AttachmentRefusal.entries.firstOrNull { it.name == row.refusal } ?: AttachmentRefusal.REFUSED,
                detail = row.refusalDetail,
            )
        }

    /** The transaction is gone (deleted, or discarded before it synced): so are its files. */
    suspend fun dropFor(transactionId: String) = mutex.withLock {
        val folder = folder()
        dao.queuedAttachmentsOf(transactionId).forEach { row ->
            dao.deleteQueuedAttachment(row.id)
            store.delete(folder, row.id)
        }
    }

    /**
     * Uploads every file whose transaction Securo has, then deletes the copy. Offline, an untrusted
     * certificate or a server error keep the rest for the next pass; a refusal (type, size, count,
     * view-only) drops the file and keeps the reason for the form; a transaction Securo no longer
     * has drops it quietly. Once any went up, a sync is requested so the row's attachment count follows.
     */
    suspend fun upload() {
        val folder = folder()
        dropFilesWithoutRow(folder)
        var uploaded = false
        for (queued in dao.queuedAttachments()) {
            val transaction = dao.get(queued.transactionId)
            // Queued on a local id the push already swapped: it follows the row.
            val swapped = if (transaction == null) dao.swappedTo(queued.transactionId) else null
            if (swapped != null) dao.renameQueuedAttachments(queued.transactionId, swapped)
            when {
                swapped != null -> Unit
                // Deleted on the device, or never made it to Securo and gone: nothing to attach to.
                transaction?.syncState == SyncState.PENDING_DELETE -> drop(folder, queued)
                transaction == null && queued.transactionId.startsWith(TransactionEntity.LOCAL_ID_PREFIX) -> drop(folder, queued)
                // Not on Securo yet: the next push sends the row first.
                transaction?.isLocalOnly == true -> Unit
                else -> when (send(folder, queued)) {
                    Sent.UPLOADED -> uploaded = true
                    Sent.DROPPED -> Unit
                    Sent.LATER -> break
                }
            }
        }
        if (uploaded) syncRequester.requestSync()
    }

    private enum class Sent { UPLOADED, DROPPED, LATER }

    private suspend fun send(folder: String, queued: QueuedAttachmentEntity): Sent {
        val bytes = when (val read = store.readBytes(folder, queued.id, limit = queued.size)) {
            is FileResult.Ok -> read.value
            // The key can't be loaded right now: the copy stays for the next pass.
            is FileResult.Failed if read.problem == FileProblem.UNREADABLE -> return Sent.LATER
            is FileResult.Failed -> {
                refuse(folder, queued, AttachmentRefusal.LOST, detail = null)
                return Sent.DROPPED
            }
        }
        val result = remote.uploadAttachment(queued.transactionId, safeFileName(queued.filename, DEFAULT_NAME), queued.contentType, bytes)
        if (result is TransactionsResult.Success) {
            drop(folder, queued)
            dao.incrementAttachmentCount(queued.transactionId)
            return Sent.UPLOADED
        }
        val failure = result as TransactionsResult.Failure
        return when (failure.error) {
            TransactionsError.NOT_FOUND -> {
                drop(folder, queued)
                Sent.DROPPED
            }
            TransactionsError.REJECTED, TransactionsError.READ_ONLY, TransactionsError.TOO_LARGE -> {
                refuse(folder, queued, AttachmentRefusal.REFUSED, failure.message)
                Sent.DROPPED
            }
            TransactionsError.OFFLINE, TransactionsError.UNTRUSTED_CERTIFICATE, TransactionsError.SERVER_ERROR, TransactionsError.UNSUPPORTED -> Sent.LATER
        }
    }

    private suspend fun drop(folder: String, queued: QueuedAttachmentEntity) {
        dao.deleteQueuedAttachment(queued.id)
        store.delete(folder, queued.id)
    }

    /** The file goes; the row stays, marked, until the form shows why (unless the user removed it meanwhile). */
    private suspend fun refuse(folder: String, queued: QueuedAttachmentEntity, reason: AttachmentRefusal, detail: String?) {
        store.delete(folder, queued.id)
        if (dao.queuedAttachment(queued.id) == null) return
        dao.upsertQueuedAttachment(queued.copy(syncState = SyncState.CONFLICT, refusal = reason.name, refusalDetail = detail))
    }

    /** Files whose row is gone (a destructive database upgrade, a crash between the two writes). */
    private suspend fun dropFilesWithoutRow(folder: String) = mutex.withLock {
        val known = dao.queuedAttachmentIds().toSet()
        (store.ids(folder) - known).forEach { store.delete(folder, it) }
    }

    /** The folder of the database this call's rows are in: the pinned workspace's, else the active one's. */
    private fun folder(): String {
        val pinned = PinnedWorkspace.current()
        return EncryptedFileStore.workspaceFolder(if (pinned != null) pinned.database else sessionManager.workspaceDatabase.value)
    }

    private fun QueuedAttachment.toEntity(transactionId: String) =
        QueuedAttachmentEntity(id, transactionId, filename, contentType, size, addedAtEpochMillis = clock.nowMillis())

    private fun QueuedAttachmentEntity.toModel() = QueuedAttachment(id, filename, contentType, size)

    private companion object {
        /** The name of a file whose own was unusable. */
        const val DEFAULT_NAME = "attachment"
    }
}
