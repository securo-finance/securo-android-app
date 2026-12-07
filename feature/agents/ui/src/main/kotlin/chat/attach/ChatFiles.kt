package com.usesecuro.feature.agents.ui.chat.attach

import androidx.compose.ui.graphics.ImageBitmap

/** Why a picked file isn't attached, in the words the web uses for the same refusals. */
internal enum class AttachProblem { TYPE, COUNT, SIZE, UNREADABLE, NO_CAMERA }

/** A picked file made ready to send: its bytes (a photo shrunk to a JPEG), or why it can't go. */
internal sealed interface PreparedFile {
    class Ready(
        val name: String,
        val mediaType: String,
        val bytes: ByteArray,
        /** A small picture of a photo for the field and the bubble; `null` for a PDF. */
        val thumbnail: ImageBitmap?,
    ) : PreparedFile

    data class Refused(val problem: AttachProblem) : PreparedFile
}

/**
 * Reads what the person picked or photographed for the agent. Main-safe. A photo is decoded the
 * right way up, shrunk and sent as a JPEG, which also leaves out its metadata (where it was taken);
 * a PDF goes as it is. Only what the server reads is taken: PNG, JPEG, WebP, HEIC (converted) and PDF.
 */
internal interface ChatFiles {
    suspend fun prepare(uri: String): PreparedFile

    /** Where the camera app writes a new photo (a `content://` address of this app); `null` if it can't be made. */
    suspend fun cameraTarget(): String?
}
