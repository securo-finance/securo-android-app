package com.usesecuro.feature.invoices.ui.settings

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.DocumentRenderer
import com.usesecuro.core.files.FileKind
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.kindOf
import com.usesecuro.core.files.sniffKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.LOGO_UPLOAD_LIMIT_BYTES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The image types Securo turns into a logo (it re-encodes them as PNG). */
internal val LogoKinds = setOf(FileKind.PNG, FileKind.JPG, FileKind.WEBP, FileKind.GIF)

/** The picker's types for a logo. */
internal val LogoMimeTypes: Array<String> = LogoKinds.map { it.mimeType }.toTypedArray()

/** The name of a picked logo whose provider gives none. */
private const val DEFAULT_LOGO_NAME = "logo"

/** What the name tells before the file is read: one of the image types Securo takes. */
internal fun checkLogoName(filename: String): FileProblem? = if (kindOf(extensionOf(filename)) in LogoKinds) null else FileProblem.NOT_ALLOWED

/** A picked logo by its content: such an image, and the one its name says; `null` when fine. */
internal fun checkLogo(filename: String, bytes: ByteArray): FileProblem? = checkLogoName(filename) ?: when {
    bytes.isEmpty() -> FileProblem.EMPTY
    bytes.size > LOGO_UPLOAD_LIMIT_BYTES -> FileProblem.TOO_LARGE
    sniffKind(bytes) != kindOf(extensionOf(filename)) -> FileProblem.WRONG_CONTENT
    else -> null
}

/** A downloaded logo is shown only when it is one of those images (never a PDF or anything else). */
internal fun isLogoImage(bytes: ByteArray): Boolean = sniffKind(bytes) in LogoKinds

/** What happened to the logo, for a snackbar. */
internal sealed interface LogoMessage {
    data object Uploaded : LogoMessage

    data object Removed : LogoMessage

    data class Refused(val problem: FileProblem) : LogoMessage

    data class Failed(val error: InvoicesError, val code: String?, val detail: String?) : LogoMessage
}

@Immutable
internal data class LogoState(
    val image: ImageBitmap? = null,
    val isBusy: Boolean = false,
    val message: LogoMessage? = null,
)

/**
 * The workspace's logo: shown from Securo (a bounded download, checked to be an image, decoded with
 * sampling), replaced by a picked image (checked by name, read up to [LOGO_UPLOAD_LIMIT_BYTES],
 * checked by content, sent with its real type) or removed. Each change hands back the settings
 * Securo answered with ([onSettings]). Nothing touches the disk.
 */
internal class InvoiceLogo(
    private val repository: InvoicesRepository,
    private val documentFiles: DocumentFiles,
    private val renderer: DocumentRenderer,
    private val scope: CoroutineScope,
    private val onSettings: (InvoiceSettings) -> Unit,
) {
    private val _state = MutableStateFlow(LogoState())
    val state: StateFlow<LogoState> = _state.asStateFlow()
    private var shownId: String? = null

    /** Shows the logo [logoId] (none when `null`); the same one isn't downloaded twice. */
    fun show(logoId: String?) {
        if (logoId == shownId && (logoId == null || _state.value.image != null)) return
        shownId = logoId
        if (logoId == null) return _state.update { it.copy(image = null) }
        scope.launch {
            val bytes = (repository.logo(logoId) as? InvoicesResult.Success)?.value?.takeIf(::isLogoImage)
            val image = bytes?.let { renderer.image(it, PREVIEW_SIDE) }?.asImageBitmap()
            if (shownId == logoId) _state.update { it.copy(image = image) }
        }
    }

    /** Uploads the picked image at [uri] (`null`: the user backed out). */
    fun upload(uri: String?) {
        if (uri == null || _state.value.isBusy) return
        _state.update { it.copy(isBusy = true) }
        scope.launch {
            try {
                val name = when (val info = documentFiles.describe(uri, DEFAULT_LOGO_NAME)) {
                    is FileResult.Ok -> info.value.name
                    is FileResult.Failed -> return@launch refuse(info.problem)
                }
                checkLogoName(name)?.let { return@launch refuse(it) }
                val bytes = when (val read = documentFiles.read(uri, LOGO_UPLOAD_LIMIT_BYTES, DEFAULT_LOGO_NAME)) {
                    is FileResult.Ok -> read.value.bytes
                    is FileResult.Failed -> return@launch refuse(read.problem)
                }
                checkLogo(name, bytes)?.let { return@launch refuse(it) }
                val kind = sniffKind(bytes) ?: return@launch refuse(FileProblem.WRONG_CONTENT)
                when (val result = repository.uploadLogo(name, kind.mimeType, bytes)) {
                    is InvoicesResult.Success -> {
                        onSettings(result.value)
                        _state.update { it.copy(message = LogoMessage.Uploaded) }
                    }
                    is InvoicesResult.Failure -> fail(result)
                }
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    /** Removes it (the screen confirms first). */
    fun remove() {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true) }
        scope.launch {
            when (val result = repository.removeLogo()) {
                is InvoicesResult.Success -> {
                    onSettings(result.value)
                    _state.update { it.copy(message = LogoMessage.Removed) }
                }
                is InvoicesResult.Failure -> fail(result)
            }
            _state.update { it.copy(isBusy = false) }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun refuse(problem: FileProblem) = _state.update { it.copy(message = LogoMessage.Refused(problem)) }

    private fun fail(result: InvoicesResult.Failure) = _state.update { it.copy(message = LogoMessage.Failed(result.error, result.code, result.message)) }

    private companion object {
        /** About twice the size the logo is drawn at. */
        const val PREVIEW_SIDE = 512
    }
}
