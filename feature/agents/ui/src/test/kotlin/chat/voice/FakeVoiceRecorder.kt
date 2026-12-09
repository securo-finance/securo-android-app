package com.usesecuro.feature.agents.ui.chat.voice

/** A microphone that hears what the test says: a clip of [clip] bytes, at [loudness]. */
internal class FakeVoiceRecorder : VoiceRecorder {
    var opens = true
    var clip: ByteArray? = ByteArray(CLIP_SIZE)
    var loudness = 0.5f
    var recording = false
        private set
    var cancelled = 0
        private set

    override suspend fun start(): Boolean {
        recording = opens
        return opens
    }

    override fun level(): Float = loudness

    override suspend fun stop(): ByteArray? {
        recording = false
        return clip
    }

    override fun cancel() {
        recording = false
        cancelled++
    }

    private companion object {
        const val CLIP_SIZE = 64
    }
}
