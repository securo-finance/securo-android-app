package com.usesecuro.feature.transactions.ui.attachments

import com.usesecuro.core.files.PickedFile
import com.usesecuro.core.files.PickProblem
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.DocumentRenderer
import com.usesecuro.core.files.MAX_PREVIEW_PAGES
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.mimeTypeFor
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachment
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the section says after an action, shortly. */
internal sealed interface AttachmentMessage {
    data class Rejected(val filename: String, val problem: PickProblem) : AttachmentMessage

    /** Securo refused or couldn't be reached; [detail] is its own words when it gave some. */
    data class Failed(val error: TransactionsError, val detail: String?) : AttachmentMessage

    /** "Download" couldn't write the file where the user chose; nothing half-written is left. */
    data class SaveFailed(val problem: FileProblem) : AttachmentMessage

    data object Saved : AttachmentMessage
}

/** The file opened full screen: an image, or a PDF's pages. */
internal data class AttachmentPreview(
    val attachment: TransactionAttachment,
    val pages: List<ImageBitmap> = emptyList(),
    val isLoading: Boolean = true,
)

internal data class AttachmentsUiState(
    val rules: AttachmentRules = AttachmentRules.Defaults,
    /** `null` while loading. */
    val attachments: List<TransactionAttachment>? = null,
    /** Names of files being uploaded. */
    val uploading: List<String> = emptyList(),
    val preview: AttachmentPreview? = null,
    val message: AttachmentMessage? = null,
    val loadFailed: Boolean = false,
) {
    val count: Int get() = attachments.orEmpty().size + uploading.size
    val canAdd: Boolean get() = attachments != null && count < rules.maxPerTransaction
}

/** Attachments of one synced transaction, straight from Securo (online, like the web). */
@HiltViewModel(assistedFactory = AttachmentsViewModel.Factory::class)
internal class AttachmentsViewModel @AssistedInject constructor(
    @Assisted private val transactionId: String,
    private val repository: TransactionAttachmentsRepository,
    private val settingsRepository: SettingsRepository,
    private val renderer: DocumentRenderer,
    private val documentFiles: DocumentFiles,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(transactionId: String): AttachmentsViewModel
    }

    private val _uiState = MutableStateFlow(AttachmentsUiState())
    val uiState: StateFlow<AttachmentsUiState> = _uiState.asStateFlow()
    private var previewJob: Job? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val rules = repository.rules().limitedTo(settingsRepository.preferences.first().attachmentMaxSizeMb)
            when (val result = repository.list(transactionId)) {
                // Attachments are listed but not decoded: a server-planted file is only rendered
                // in-process when the user taps Preview, never automatically on open (SECURITY_PENDING #3).
                is TransactionsResult.Success ->
                    _uiState.update { it.copy(rules = rules, attachments = result.value, loadFailed = false) }
                is TransactionsResult.Failure -> _uiState.update { it.copy(rules = rules, loadFailed = true) }
            }
        }
    }

    /** Checks and uploads picked files ([uris] from the system picker) one by one; the rest go on when one is refused. */
    fun upload(uris: List<String>) {
        viewModelScope.launch {
            for (uri in uris) {
                val state = _uiState.value
                val (name, bytes) = when (val picked = documentFiles.pickAttachment(uri, state.rules, state.count)) {
                    is PickedFile.Accepted -> picked.name to picked.bytes
                    is PickedFile.Refused -> {
                        _uiState.update { it.copy(message = AttachmentMessage.Rejected(picked.name, picked.problem)) }
                        if (picked.problem == PickProblem.COUNT) break
                        continue
                    }
                }
                _uiState.update { it.copy(uploading = it.uploading + name) }
                val result = repository.upload(transactionId, name, mimeTypeFor(extensionOf(name)), bytes)
                _uiState.update { current ->
                    when (result) {
                        is TransactionsResult.Success -> current.copy(
                            uploading = current.uploading - name,
                            attachments = current.attachments.orEmpty() + result.value,
                        )
                        is TransactionsResult.Failure -> current.copy(uploading = current.uploading - name, message = AttachmentMessage.Failed(result.error, result.message))
                    }
                }
            }
        }
    }

    fun rename(attachment: TransactionAttachment, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            when (val result = repository.rename(transactionId, attachment.id, trimmed)) {
                is TransactionsResult.Success -> _uiState.update { state ->
                    state.copy(attachments = state.attachments?.map { if (it.id == attachment.id) result.value else it })
                }
                is TransactionsResult.Failure -> _uiState.update { it.copy(message = AttachmentMessage.Failed(result.error, result.message)) }
            }
        }
    }

    fun delete(attachment: TransactionAttachment) {
        viewModelScope.launch {
            when (val result = repository.delete(transactionId, attachment.id)) {
                is TransactionsResult.Success -> _uiState.update { state ->
                    state.copy(attachments = state.attachments?.filterNot { it.id == attachment.id })
                }
                is TransactionsResult.Failure -> _uiState.update { it.copy(message = AttachmentMessage.Failed(result.error, result.message)) }
            }
        }
    }

    /** "Download": the file goes where the user chose (the system file picker gave [uri]). */
    fun saveTo(attachment: TransactionAttachment, uri: String) {
        viewModelScope.launch {
            when (val result = repository.download(transactionId, attachment.id)) {
                is TransactionsResult.Success -> {
                    val message = when (val written = documentFiles.write(uri, result.value)) {
                        is FileResult.Ok -> AttachmentMessage.Saved
                        is FileResult.Failed -> AttachmentMessage.SaveFailed(written.problem)
                    }
                    _uiState.update { it.copy(message = message) }
                }
                is TransactionsResult.Failure -> _uiState.update { it.copy(message = AttachmentMessage.Failed(result.error, result.message)) }
            }
        }
    }

    fun openPreview(attachment: TransactionAttachment, widthPx: Int) {
        previewJob?.cancel()
        _uiState.update { it.copy(preview = AttachmentPreview(attachment)) }
        previewJob = viewModelScope.launch {
            val pages = when (val result = repository.download(transactionId, attachment.id)) {
                is TransactionsResult.Success -> when {
                    attachment.isPdf -> renderer.pdfPages(result.value, widthPx, MAX_PREVIEW_PAGES)
                    attachment.isImage -> listOfNotNull(renderer.image(result.value, PREVIEW_SIDE))
                    else -> emptyList()
                }.map { it.asImageBitmap() }
                is TransactionsResult.Failure -> {
                    _uiState.update { it.copy(preview = null, message = AttachmentMessage.Failed(result.error, result.message)) }
                    return@launch
                }
            }
            _uiState.update { state -> state.copy(preview = state.preview?.takeIf { it.attachment.id == attachment.id }?.copy(pages = pages, isLoading = false)) }
        }
    }

    fun closePreview() {
        previewJob?.cancel()
        _uiState.update { it.copy(preview = null) }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    private companion object {
        const val PREVIEW_SIDE = 2048
    }
}
