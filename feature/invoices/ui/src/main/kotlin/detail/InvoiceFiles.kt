package com.usesecuro.feature.invoices.ui.detail

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.DocumentRenderer
import com.usesecuro.core.files.FileKind
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.safeFileName
import com.usesecuro.core.files.sniffKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDocument
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A document shown full screen while it's open: its pages once rendered. */
@Immutable
internal data class DocumentPreview(
    /** The invoice's own file; `null` for a filed document. */
    val document: InvoiceDocument? = null,
    val title: String,
    val pages: List<ImageBitmap> = emptyList(),
    val isLoading: Boolean = true,
)

/** A downloaded file waiting for the user to pick where to save it. */
@Immutable
internal data class PendingSave(
    val fileName: String,
    val mimeType: String,
    /** The picker was opened (not again after a rotation). */
    val asked: Boolean = false,
)

/** What happened to a download, preview or save, for a snackbar. */
internal sealed interface FileMessage {
    data class Saved(val fileName: String) : FileMessage

    /** Securo refused or couldn't be reached ([code] a ledger rule such as `no_document_filed`). */
    data class Failed(val error: InvoicesError, val code: String?, val detail: String?) : FileMessage

    /** The download wasn't the document it claims to be, or the save didn't work. */
    data class Problem(val problem: FileProblem) : FileMessage
}

@Immutable
internal data class InvoiceFilesState(
    /** The document being downloaded. */
    val busy: InvoiceDocument? = null,
    val preview: DocumentPreview? = null,
    val pendingSave: PendingSave? = null,
    val message: FileMessage? = null,
)

/**
 * The invoice's PDF and statement: downloaded with a limit (the repository's), checked by their
 * content before anything is shown or saved (a PDF; the invoice's filed document may also be an
 * image), then either rendered for a preview (through a temporary file the renderer deletes) or
 * written where the user chose with the system picker. Nothing else touches the disk, and the
 * bytes are dropped once used.
 */
internal class InvoiceFiles(
    private val invoiceId: String,
    private val repository: InvoicesRepository,
    private val documentFiles: DocumentFiles,
    private val renderer: DocumentRenderer,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(InvoiceFilesState())
    val state: StateFlow<InvoiceFilesState> = _state.asStateFlow()
    private var previewJob: Job? = null

    /** The bytes of [InvoiceFilesState.pendingSave], kept in memory only until it's saved or dropped. */
    private var pendingBytes: ByteArray? = null

    /** Downloads [document] and shows it, [title] on top, pages [widthPx] wide. */
    fun preview(document: InvoiceDocument, title: String, widthPx: Int) {
        previewJob?.cancel()
        _state.update { it.copy(preview = DocumentPreview(document, title)) }
        previewJob = scope.launch {
            val (bytes, kind) = download(document) ?: return@launch _state.update { it.copy(preview = null) }
            val pages = renderer.pages(bytes, kind, widthPx).map { it.asImageBitmap() }
            _state.update { state -> state.copy(preview = state.preview?.takeIf { it.document == document }?.copy(pages = pages, isLoading = false)) }
        }
    }

    fun closePreview() {
        previewJob?.cancel()
        _state.update { it.copy(preview = null) }
    }

    /**
     * Downloads [document] for saving; once checked, [InvoiceFilesState.pendingSave] asks the
     * screen for a place, named [baseName] (made safe) with the type's extension.
     */
    fun prepareSave(document: InvoiceDocument, baseName: String) {
        if (_state.value.busy != null) return
        scope.launch {
            val (bytes, kind) = download(document) ?: return@launch
            pendingBytes = bytes
            val extension = kind.extensions.first()
            val name = safeFileName("$baseName.$extension", fallback = "$DEFAULT_NAME.$extension")
            _state.update { it.copy(pendingSave = PendingSave(name, kind.mimeType)) }
        }
    }

    /** The screen opened the system picker for the pending save. */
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
                is FileResult.Ok -> FileMessage.Saved(pending.fileName)
                is FileResult.Failed -> FileMessage.Problem(written.problem)
            }
            _state.update { it.copy(message = message) }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** The checked bytes and their kind, or `null` after saying why not. */
    private suspend fun download(document: InvoiceDocument): Pair<ByteArray, FileKind>? {
        _state.update { it.copy(busy = document) }
        val result = repository.download(invoiceId, document)
        _state.update { it.copy(busy = null) }
        return when (result) {
            is InvoicesResult.Failure -> {
                _state.update { it.copy(message = FileMessage.Failed(result.error, result.code, result.message)) }
                null
            }
            is InvoicesResult.Success -> {
                val kind = acceptedKind(result.value, document)
                if (kind == null) _state.update { it.copy(message = FileMessage.Problem(FileProblem.WRONG_CONTENT)) }
                kind?.let { result.value to it }
            }
        }
    }

    private companion object {
        const val DEFAULT_NAME = "invoice"
    }
}

/**
 * What a downloaded document really is, by its content (spec CODE-4): a statement is always a PDF;
 * an invoice is Securo's PDF or the document filed for it, a PDF or an image. `null` for anything
 * else, which is neither shown nor saved.
 */
internal fun acceptedKind(bytes: ByteArray, document: InvoiceDocument): FileKind? {
    val kind = sniffKind(bytes) ?: return null
    return when (document) {
        InvoiceDocument.STATEMENT -> kind.takeIf { it == FileKind.PDF }
        InvoiceDocument.INVOICE -> kind
    }
}
