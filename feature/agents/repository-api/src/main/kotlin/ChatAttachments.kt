package com.usesecuro.feature.agents.repositoryapi

/** What the server reads in a chat file: a photo (PNG, JPEG, WebP) or a PDF. */
enum class AttachmentKind { IMAGE, PDF }

/**
 * A file on a message, as the conversation keeps it: never the file itself. [id] is the app's own
 * id for the file, which keys its preview on this phone; messages sent elsewhere have none.
 */
data class ChatAttachment(
    val id: String?,
    val name: String,
    val kind: AttachmentKind,
    val sizeBytes: Long,
)

/** A file to send with a message, already checked and shrunk; [bytes] go once, base64 encoded. */
class OutgoingAttachment(
    val id: String,
    val name: String,
    val mediaType: String,
    val bytes: ByteArray,
) {
    val kind: AttachmentKind get() = if (mediaType == PDF_MEDIA_TYPE) AttachmentKind.PDF else AttachmentKind.IMAGE

    val meta: ChatAttachment get() = ChatAttachment(id, name, kind, bytes.size.toLong())

    companion object {
        const val PDF_MEDIA_TYPE = "application/pdf"

        /** The server's limits: three files a message, 10 MB together once decoded. */
        const val MAX_FILES = 3
        const val MAX_TOTAL_BYTES = 10L * 1024 * 1024
    }
}
