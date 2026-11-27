package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.files.PickedFile
import com.usesecuro.core.files.PickProblem
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.asImageBitmap
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.DocumentRenderer
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.safeFileName
import com.usesecuro.feature.invoices.repositoryapi.AttachmentDetails
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachment
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What happened to a document, for a snackbar. */
internal sealed interface DocumentMessage {
    data class Refused(val filename: String, val problem: PickProblem) : DocumentMessage

    data class Uploaded(val filename: String) : DocumentMessage

    data object Updated : DocumentMessage

    data object Deleted : DocumentMessage

    data class Saved(val fileName: String) : DocumentMessage

    /** Securo refused or couldn't be reached. */
    data class Failed(val error: InvoicesError, val code: String?, val detail: String?) : DocumentMessage

    /** The download isn't what its name says, can't be shown, or the save didn't work. */
    data class Problem(val problem: FileProblem) : DocumentMessage

    /** A type the app can't draw: it can still be saved. */
    data object CantPreview : DocumentMessage
}

@Immutable
internal data class InvoiceAttachmentsState(
    val rules: AttachmentRules = AttachmentRules.Defaults,
    /** `null` while loading (or when it couldn't be read: [loadFailed]). */
    val attachments: List<InvoiceAttachment>? = null,
    val loadFailed: Boolean = false,
    /** The name of the file being uploaded. */
    val uploading: String? = null,
    /** The document being downloaded, updated or deleted. */
    val busyId: String? = null,
    /** Details chosen for the next upload, waiting for the system picker. */
    val pendingDetails: AttachmentDetails? = null,
    val preview: DocumentPreview? = null,
    val pendingSave: PendingSave? = null,
    val message: DocumentMessage? = null,
) {
    val count: Int get() = attachments.orEmpty().size + (if (uploading != null) 1 else 0)
    val canAdd: Boolean get() = attachments != null && uploading == null && count < rules.maxPerInvoice
}

/**
 * The invoice's filed documents (Securo's invoice attachments), online like the web. Uploads are
 * checked first like transaction attachments ([pickDocument]: count and type by name, then a read
 * bounded by the server's size limit, then the content). Downloads are bounded by that same limit
 * and checked by content ([checkDownloaded]) before a preview (rendered through a temporary file
 * the renderer deletes) or a save (written where the user chose); the bytes are dropped after use.
 */
internal class InvoiceAttachments(
    private val invoiceId: String,
    private val repository: InvoicesRepository,
    private val rulesSource: TransactionAttachmentsRepository,
    private val documentFiles: DocumentFiles,
    private val renderer: DocumentRenderer,
    private val scope: CoroutineScope,
    /** A change to the primary document changes what the invoice's PDF is. */
    private val onChanged: () -> Unit = {},
) {
    private val _state = MutableStateFlow(InvoiceAttachmentsState())
    val state: StateFlow<InvoiceAttachmentsState> = _state.asStateFlow()
    private var previewJob: Job? = null
    private var pendingBytes: ByteArray? = null

    fun load() {
        scope.launch {
            val rules = rulesSource.rules()
            _state.update { state ->
                when (val result = repository.attachments(invoiceId)) {
                    is InvoicesResult.Success -> state.copy(rules = rules, attachments = result.value, loadFailed = false)
                    is InvoicesResult.Failure -> state.copy(rules = rules, loadFailed = true)
                }
            }
        }
    }

    /** "Add document": keeps [details] while the system picker is open. */
    fun startUpload(details: AttachmentDetails) = _state.update { it.copy(pendingDetails = details) }

    /** The picker's file ([uri], `null` when the user backed out), checked, then uploaded with the details chosen. */
    fun upload(uri: String?) {
        val details = _state.value.pendingDetails ?: return
        _state.update { it.copy(pendingDetails = null) }
        if (uri == null) return
        scope.launch {
            val state = _state.value
            val picked = documentFiles.pickDocument(uri, state.rules, state.count)
            if (picked is PickedFile.Refused) return@launch _state.update { it.copy(message = DocumentMessage.Refused(picked.name, picked.problem)) }
            picked as PickedFile.Accepted
            _state.update { it.copy(uploading = picked.name) }
            val result = repository.uploadAttachment(invoiceId, picked.name, picked.contentType, picked.bytes, details)
            _state.update { current ->
                when (result) {
                    is InvoicesResult.Success -> current.copy(
                        uploading = null,
                        attachments = current.attachments.orEmpty().withChange(result.value),
                        message = DocumentMessage.Uploaded(picked.name),
                    )
                    is InvoicesResult.Failure -> current.copy(uploading = null, message = DocumentMessage.Failed(result.error, result.code, result.message))
                }
            }
            if (result is InvoicesResult.Success && details.isPrimary) onChanged()
        }
    }

    /** Saves a document's kind, number, date and whether it's the invoice's document. */
    fun update(attachment: InvoiceAttachment, details: AttachmentDetails) = busy(attachment) {
        when (val result = repository.updateAttachment(invoiceId, attachment.id, details)) {
            is InvoicesResult.Success -> {
                _state.update { it.copy(attachments = it.attachments.orEmpty().withChange(result.value), message = DocumentMessage.Updated) }
                if (attachment.isPrimary != details.isPrimary) onChanged()
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Deletes it (the screen confirms first). */
    fun delete(attachment: InvoiceAttachment) = busy(attachment) {
        when (val result = repository.deleteAttachment(invoiceId, attachment.id)) {
            is InvoicesResult.Success -> {
                _state.update { state -> state.copy(attachments = state.attachments?.filterNot { it.id == attachment.id }, message = DocumentMessage.Deleted) }
                if (attachment.isPrimary) onChanged()
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Downloads it and shows it, pages [widthPx] wide; a type the app can't draw is said instead. */
    fun preview(attachment: InvoiceAttachment, widthPx: Int) {
        previewJob?.cancel()
        val title = displayName(attachment)
        _state.update { it.copy(preview = DocumentPreview(title = title)) }
        previewJob = scope.launch {
            val checked = download(attachment) ?: return@launch _state.update { it.copy(preview = null) }
            val kind = checked.kind ?: return@launch _state.update { it.copy(preview = null, message = DocumentMessage.CantPreview) }
            val pages = renderer.pages(checked.bytes, kind, widthPx).map { it.asImageBitmap() }
            _state.update { state -> state.copy(preview = state.preview?.takeIf { it.title == title }?.copy(pages = pages, isLoading = false)) }
        }
    }

    fun closePreview() {
        previewJob?.cancel()
        _state.update { it.copy(preview = null) }
    }

    /** Downloads it for saving; once checked, [InvoiceAttachmentsState.pendingSave] asks the screen for a place. */
    fun prepareSave(attachment: InvoiceAttachment) {
        if (_state.value.busyId != null) return
        scope.launch {
            val checked = download(attachment) ?: return@launch
            pendingBytes = checked.bytes
            _state.update { it.copy(pendingSave = PendingSave(displayName(attachment), checked.mimeType)) }
        }
    }

    fun onPickerShown() = _state.update { it.copy(pendingSave = it.pendingSave?.copy(asked = true)) }

    /** Writes the pending document to [uri] (from the system picker); `null` when the user backed out. */
    fun saveTo(uri: String?) {
        val pending = _state.value.pendingSave ?: return
        val bytes = pendingBytes
        pendingBytes = null
        _state.update { it.copy(pendingSave = null) }
        if (uri == null || bytes == null) return
        scope.launch {
            val message = when (val written = documentFiles.write(uri, bytes)) {
                is FileResult.Ok -> DocumentMessage.Saved(pending.fileName)
                is FileResult.Failed -> DocumentMessage.Problem(written.problem)
            }
            _state.update { it.copy(message = message) }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** The checked bytes, at most the server's upload limit, or `null` after saying why not. */
    private suspend fun download(attachment: InvoiceAttachment): CheckedDocument? {
        _state.update { it.copy(busyId = attachment.id) }
        val result = repository.downloadAttachment(invoiceId, attachment.id, _state.value.rules.maxFileSizeBytes)
        _state.update { it.copy(busyId = null) }
        return when (result) {
            is InvoicesResult.Failure -> {
                fail(result)
                null
            }
            is InvoicesResult.Success -> checkDownloaded(attachment.filename, result.value).also { checked ->
                if (checked == null) _state.update { it.copy(message = DocumentMessage.Problem(FileProblem.WRONG_CONTENT)) }
            }
        }
    }

    private fun busy(attachment: InvoiceAttachment, block: suspend () -> Unit) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = attachment.id) }
        scope.launch {
            try {
                block()
            } finally {
                _state.update { it.copy(busyId = null) }
            }
        }
    }

    private fun fail(result: InvoicesResult.Failure) = _state.update { it.copy(message = DocumentMessage.Failed(result.error, result.code, result.message)) }
}

/** The list with [changed] in place (or added); only one document is primary, the primary first like Securo. */
internal fun List<InvoiceAttachment>.withChange(changed: InvoiceAttachment): List<InvoiceAttachment> {
    val replaced = if (any { it.id == changed.id }) map { if (it.id == changed.id) changed else it } else this + changed
    val single = if (changed.isPrimary) replaced.map { if (it.id != changed.id && it.isPrimary) it.copy(isPrimary = false) else it } else replaced
    return single.sortedByDescending { it.isPrimary }
}

/** The stored name made safe to show and to suggest when saving (keeping its extension). */
internal fun displayName(attachment: InvoiceAttachment): String {
    val extension = extensionOf(attachment.filename).ifEmpty { null }
    return safeFileName(attachment.filename, fallback = listOfNotNull(DEFAULT_DOCUMENT_NAME, extension).joinToString("."))
}
