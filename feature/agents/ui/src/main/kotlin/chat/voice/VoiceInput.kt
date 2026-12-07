package com.usesecuro.feature.agents.ui.chat.voice

import androidx.compose.runtime.Immutable
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import com.usesecuro.feature.agents.repositoryapi.Transcription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class VoicePhase { IDLE, RECORDING, TRANSCRIBING }

/** Why a spoken message didn't become text, in the web's words. */
internal enum class VoiceProblem { NO_MICROPHONE, EMPTY, FAILED, OFF }

/** The microphone in the chat: whether it shows, and the clip being recorded or read. */
@Immutable
internal data class VoiceUi(
    /** A workspace owner turned voice input on, on the web. */
    val available: Boolean = false,
    val phase: VoicePhase = VoicePhase.IDLE,
    val seconds: Int = 0,
    /** The latest loudness readings, oldest first, 0 to 1 each: the live wave. */
    val levels: List<Float> = emptyList(),
) {
    val isBusy: Boolean get() = phase != VoicePhase.IDLE
}

/**
 * Speaking a message, as the web does it: tap to record, tap to stop, and the text lands in the
 * field to be read and fixed before sending (a mistaken word in a question about money costs more
 * than a second look). The clip stops itself at two minutes, and is never stored.
 */
internal class VoiceInput(
    private val scope: CoroutineScope,
    private val recorder: VoiceRecorder,
    private val repository: AgentsRepository,
    private val update: ((VoiceUi) -> VoiceUi) -> Unit,
    private val onText: (String) -> Unit,
    private val onProblem: (VoiceProblem) -> Unit,
    private val onFailed: (Transcription.Failed) -> Unit,
) {
    private var phase = VoicePhase.IDLE
    private var job: Job? = null

    /** Asks the server whether the microphone shows; checked again on each chat opened. */
    fun check() {
        scope.launch {
            val enabled = repository.voiceInputEnabled()
            update { it.copy(available = enabled) }
        }
    }

    fun start() {
        if (phase != VoicePhase.IDLE) return
        phase = VoicePhase.RECORDING
        job = scope.launch {
            if (!recorder.start()) {
                idle()
                onProblem(VoiceProblem.NO_MICROPHONE)
                return@launch
            }
            update { it.copy(phase = VoicePhase.RECORDING, seconds = 0, levels = emptyList()) }
            var ticks = 0
            while (ticks < MAX_TICKS) {
                delay(TICK_MILLIS)
                ticks++
                val level = recorder.level()
                update { it.copy(seconds = ticks / TICKS_PER_SECOND, levels = (it.levels + level).takeLast(WAVE_BARS)) }
            }
            transcribe()
        }
    }

    /** Stops and reads the clip: its text goes to the field. */
    fun stop() {
        if (phase != VoicePhase.RECORDING) return
        job?.cancel()
        job = scope.launch { transcribe() }
    }

    /** Throws the clip away, also while it is being read (a slow network): nothing lands in the field. */
    fun cancel() {
        if (phase == VoicePhase.IDLE) return
        job?.cancel()
        job = null
        recorder.cancel()
        idle()
    }

    private suspend fun transcribe() {
        phase = VoicePhase.TRANSCRIBING
        update { it.copy(phase = VoicePhase.TRANSCRIBING) }
        val clip = recorder.stop()
        if (clip == null) {
            idle()
            onProblem(VoiceProblem.EMPTY)
            return
        }
        val result = repository.transcribe(clip, Transcription.MEDIA_TYPE)
        idle()
        when (result) {
            is Transcription.Text -> if (result.text.isBlank()) onProblem(VoiceProblem.EMPTY) else onText(result.text)
            is Transcription.Failed -> when {
                // Turned off on the web since the chat opened: the microphone goes away.
                result.error == AgentsError.UNAVAILABLE -> {
                    update { it.copy(available = false) }
                    onProblem(VoiceProblem.OFF)
                }
                result.error == AgentsError.SERVER_ERROR && result.message == null -> onProblem(VoiceProblem.FAILED)
                else -> onFailed(result)
            }
        }
    }

    private fun idle() {
        phase = VoicePhase.IDLE
        update { it.copy(phase = VoicePhase.IDLE, seconds = 0, levels = emptyList()) }
    }

    companion object {
        const val TICK_MILLIS = 100L
        private const val TICKS_PER_SECOND = 10
        private const val MAX_TICKS = Transcription.MAX_SECONDS * TICKS_PER_SECOND

        /** How many readings the wave shows: about three seconds of speech. */
        const val WAVE_BARS = 32
    }
}
