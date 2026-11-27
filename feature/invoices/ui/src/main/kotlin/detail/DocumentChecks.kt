package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileKind
import com.usesecuro.core.files.PickRules
import com.usesecuro.core.files.PickedFile
import com.usesecuro.core.files.pickChecked
import com.usesecuro.core.files.GENERIC_MIME_TYPE
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.kindOf
import com.usesecuro.core.files.sniffKind
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules

/** The name of a picked file whose provider gives none. */
internal const val DEFAULT_DOCUMENT_NAME = "document"

/** The server's rules as an invoice's document picks see them. */
internal fun AttachmentRules.pickRules() = PickRules(extensions, maxFileSizeBytes, maxPerInvoice)

/**
 * The file at [uri] (from the system picker), checked like transaction attachments
 * ([pickChecked]: count and type by name, then a bounded read, then the content), sent with its
 * sniffed type.
 */
internal suspend fun DocumentFiles.pickDocument(uri: String, rules: AttachmentRules, attached: Int): PickedFile =
    pickChecked(uri, rules.pickRules(), attached, DEFAULT_DOCUMENT_NAME)

/** A downloaded document that passed its check; [kind] is `null` for a type the app can't show (save only). */
internal class CheckedDocument(val bytes: ByteArray, val kind: FileKind?) {
    val mimeType: String get() = kind?.mimeType ?: GENERIC_MIME_TYPE
}

/**
 * A downloaded document, by its content: when its name says a type the app knows, the bytes must
 * be that type (a PDF named `.pdf`); a type it doesn't know can only be saved. `null` for an empty
 * download or one that isn't what its name says, which is neither shown nor saved.
 */
internal fun checkDownloaded(filename: String, bytes: ByteArray): CheckedDocument? {
    if (bytes.isEmpty()) return null
    val sniffed = sniffKind(bytes)
    val named = kindOf(extensionOf(filename))
    return when {
        named != null && named != sniffed -> null
        else -> CheckedDocument(bytes, sniffed)
    }
}
