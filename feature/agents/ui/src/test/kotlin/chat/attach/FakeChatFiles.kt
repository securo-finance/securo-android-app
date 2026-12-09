package com.usesecuro.feature.agents.ui.chat.attach

import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment

/** Files by address, prepared as the test says; an unknown address can't be read. */
internal class FakeChatFiles : ChatFiles {
    val prepared = mutableMapOf<String, PreparedFile>()
    var camera: String? = "content://camera/photo.jpg"

    fun ready(uri: String, name: String, size: Int) {
        val mediaType = if (name.endsWith(".pdf")) OutgoingAttachment.PDF_MEDIA_TYPE else "image/jpeg"
        prepared[uri] = PreparedFile.Ready(name, mediaType, ByteArray(size), thumbnail = null)
    }

    override suspend fun prepare(uri: String): PreparedFile = prepared[uri] ?: PreparedFile.Refused(AttachProblem.UNREADABLE)

    override suspend fun cameraTarget(): String? = camera
}
