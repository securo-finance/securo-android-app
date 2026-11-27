package com.usesecuro.feature.transactions.ui.attachments

import com.usesecuro.core.files.PickedFile
import com.usesecuro.core.files.PickProblem
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.mimeTypeFor
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.AttachmentQueue
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.QueueResult
import com.usesecuro.feature.transactions.repositoryapi.QueuedAttachment
import com.usesecuro.feature.transactions.repositoryapi.RefusedAttachment
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

internal data class QueuedAttachmentsUiState(
    /** The server's rules (Securo's defaults until it answers), with Preferences' size limit. */
    val rules: AttachmentRules = AttachmentRules.Defaults,
    /** A new transaction: its files are drafts until it's saved ("Uploads after saving"). */
    val isDraft: Boolean = true,
    /** Kept on the device: drafts, or files queued on the saved transaction. */
    val files: List<QueuedAttachment> = emptyList(),
    /** Names of files being read and kept. */
    val adding: List<String> = emptyList(),
    val message: AttachmentMessage? = null,
    /** Files Securo refused (or the device lost) since the form was last opened. */
    val refusals: List<RefusedAttachment> = emptyList(),
) {
    val count: Int get() = files.size + adding.size
    val canAdd: Boolean get() = count < rules.maxPerTransaction
}

/** What the queued files' section calls; nothing by default (previews). */
internal class QueuedAttachmentActions(
    val onAdd: (uris: List<String>) -> Unit = {},
    val onRemove: (QueuedAttachment) -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

/**
 * Files attached before Securo has the transaction (a processor of the transaction form): picked
 * files get the same checks as uploads (type, content, size, count) and are read once, at pick
 * time (the picker's permission doesn't last), into the device's encrypted [queue]. For a new
 * transaction they're drafts: [attachTo] ties them to it on save, [discardDrafts] drops them when
 * the form is left unsaved. A saved transaction not synced yet queues them at once.
 */
internal class QueuedAttachments(
    private val queue: AttachmentQueue,
    private val attachmentsRepository: TransactionAttachmentsRepository,
    private val settingsRepository: SettingsRepository,
    private val documentFiles: DocumentFiles,
    private val scope: CoroutineScope,
) {
    private val _uiState = MutableStateFlow(QueuedAttachmentsUiState())
    val uiState: StateFlow<QueuedAttachmentsUiState> = _uiState.asStateFlow()

    /** Picks still being checked and kept; [attachTo] waits for them so Save loses none. */
    private val adding = mutableListOf<Job>()

    /** The saved transaction files queue on; `null` while they're drafts. */
    private var transactionId: String? = null

    /** Once the form knows its transaction (`null`: a new one, duplicates included: they copy no files). */
    fun start(transaction: Transaction?) {
        scope.launch {
            val rules = attachmentsRepository.rules().limitedTo(settingsRepository.preferences.first().attachmentMaxSizeMb)
            _uiState.update { it.copy(rules = rules) }
        }
        val id = transaction?.id ?: return
        transactionId = id
        _uiState.update { it.copy(isDraft = false) }
        scope.launch { queue.observe(id).collect { files -> _uiState.update { it.copy(files = files) } } }
        scope.launch {
            val refused = queue.takeRefusals(id)
            if (refused.isNotEmpty()) _uiState.update { it.copy(refusals = refused) }
        }
    }

    /** Checks and keeps picked files ([uris] from the system picker) one by one; the rest go on when one is refused. */
    fun add(uris: List<String>) {
        adding += scope.launch {
            for (uri in uris) {
                val state = _uiState.value
                val picked = when (val result = documentFiles.pickAttachment(uri, state.rules, state.count)) {
                    is PickedFile.Accepted -> result
                    is PickedFile.Refused -> {
                        _uiState.update { it.copy(message = AttachmentMessage.Rejected(result.name, result.problem)) }
                        if (result.problem == PickProblem.COUNT) break
                        continue
                    }
                }
                keep(picked.name, picked.bytes)
            }
        }
    }

    private suspend fun keep(name: String, bytes: ByteArray) {
        _uiState.update { it.copy(adding = it.adding + name) }
        val contentType = mimeTypeFor(extensionOf(name))
        val id = transactionId
        val result = if (id == null) queue.addDraft(name, contentType, bytes) else queue.add(id, name, contentType, bytes)
        _uiState.update { state ->
            when (result) {
                // Shown at once; for a saved transaction the queue's own list follows.
                is QueueResult.Queued -> state.copy(adding = state.adding - name, files = (state.files + result.attachment).distinctBy { it.id })
                is QueueResult.NotKept -> state.copy(
                    adding = state.adding - name,
                    message = AttachmentMessage.SaveFailed(if (result.noSpace) FileProblem.NO_SPACE else FileProblem.WRITE_FAILED),
                )
            }
        }
    }

    fun remove(file: QueuedAttachment) {
        _uiState.update { state -> state.copy(files = state.files.filterNot { it.id == file.id }) }
        if (transactionId == null) {
            queue.discardDrafts(listOf(file.id))
        } else {
            scope.launch { queue.remove(file.id) }
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    /** The form was saved as [savedId]: once files still being read are kept, its drafts are queued on it. */
    suspend fun attachTo(savedId: String) {
        if (transactionId != null) return
        adding.toList().joinAll()
        adding.clear()
        val drafts = _uiState.value.files
        _uiState.update { it.copy(files = emptyList()) }
        if (drafts.isNotEmpty()) queue.attachDrafts(savedId, drafts)
    }

    /** The form is gone without saving: its drafts go too. */
    fun discardDrafts() {
        if (transactionId != null) return
        queue.discardDrafts(_uiState.value.files.map { it.id })
    }
}
