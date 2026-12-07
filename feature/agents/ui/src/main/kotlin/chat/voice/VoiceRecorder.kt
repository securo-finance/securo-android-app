package com.usesecuro.feature.agents.ui.chat.voice

/**
 * Records a spoken message for the agent, one clip at a time. Main-safe. The clip lives in the
 * app's cache only while it is recorded and read; once handed back (or discarded) it is deleted.
 */
internal interface VoiceRecorder {
    /** Starts a clip; `false` when the microphone can't be opened (none, or in use by a call). */
    suspend fun start(): Boolean

    /** How loud the microphone heard since the last call, from 0 (silence) to 1. */
    fun level(): Float

    /** Ends the clip and hands back its bytes ([com.usesecuro.feature.agents.repositoryapi.Transcription.MEDIA_TYPE]); `null` when nothing was recorded. */
    suspend fun stop(): ByteArray?

    /** Ends the clip and throws it away; quick enough for the main thread (also when the chat closes). */
    fun cancel()
}
