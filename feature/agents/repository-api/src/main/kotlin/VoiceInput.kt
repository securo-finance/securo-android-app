package com.usesecuro.feature.agents.repositoryapi

/** What a recorded clip gave: its text, or why not. */
sealed interface Transcription {
    data class Text(val text: String) : Transcription

    /** [message] is the server's own words (too long, a format it can't read), when it gave some. */
    data class Failed(val error: AgentsError, val message: String? = null) : Transcription

    companion object {
        /** The web's own limit for one clip (`MAX_RECORDING_SECONDS`). */
        const val MAX_SECONDS = 120

        /** What the phone records: AAC in an MP4 container, one of the types the server reads. */
        const val MEDIA_TYPE = "audio/mp4"
    }
}
