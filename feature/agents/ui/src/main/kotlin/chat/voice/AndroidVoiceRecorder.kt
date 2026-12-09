package com.usesecuro.feature.agents.ui.chat.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.feature.agents.repositoryapi.Transcription
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * [VoiceRecorder] with [MediaRecorder]: AAC, mono, 16 kHz, which is what speech-to-text models
 * read anyway, so a two-minute clip is about half a megabyte (the server takes up to 10 MB).
 */
@Singleton
internal class AndroidVoiceRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) : VoiceRecorder {

    // Started and stopped off the main thread; read for the level and cancelled from it.
    @Volatile
    private var recorder: MediaRecorder? = null

    // Each start, stop and cancel takes a new number. A start that finds a newer number when it is
    // done (stop or cancel tapped while the microphone was still opening) releases what it opened,
    // instead of leaving it recording with nothing on screen.
    private val lock = Any()
    private var generation = 0L
    private val clip: File get() = File(File(context.cacheDir, FOLDER).apply { mkdirs() }, FILE)

    override suspend fun start(): Boolean = withContext(ioDispatcher) {
        val mine = synchronized(lock) {
            release()
            ++generation
        }
        val created = newRecorder()
        try {
            created.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            created.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            created.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            created.setAudioChannels(1)
            created.setAudioSamplingRate(SAMPLE_RATE)
            created.setAudioEncodingBitRate(BIT_RATE)
            // A little past the web's two minutes: the chat stops it on time, this is only a backstop.
            created.setMaxDuration((Transcription.MAX_SECONDS + BACKSTOP_SECONDS) * MILLIS)
            created.setOutputFile(clip.path)
            created.prepare()
            created.start()
            val current = synchronized(lock) { (generation == mine).also { if (it) recorder = created } }
            if (!current) discard(created)
            current
        } catch (_: IOException) {
            created.release()
            false
        } catch (_: RuntimeException) {
            // IllegalStateException and the microphone being taken (a call) both land here.
            created.release()
            false
        }
    }

    override fun level(): Float {
        val amplitude = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: IllegalStateException) {
            0
        }
        // Square root: speech sits low on the linear scale, so a normal voice still moves the meter.
        return sqrt(amplitude.toFloat() / MAX_AMPLITUDE).coerceIn(0f, 1f)
    }

    override suspend fun stop(): ByteArray? = withContext(ioDispatcher) {
        val current = synchronized(lock) {
            generation++
            recorder.also { recorder = null }
        } ?: return@withContext null
        val recorded = try {
            current.stop()
            true
        } catch (_: RuntimeException) {
            // Stopped before any audio was written: there is no clip.
            false
        } finally {
            current.release()
        }
        val file = clip
        try {
            if (recorded && file.length() > 0) file.readBytes() else null
        } catch (_: IOException) {
            null
        } finally {
            file.delete()
        }
    }

    override fun cancel() {
        synchronized(lock) {
            generation++
            release()
        }
        clip.delete()
    }

    private fun release() {
        val current = recorder ?: return
        recorder = null
        discard(current)
    }

    private fun discard(opened: MediaRecorder) {
        try {
            opened.stop()
        } catch (_: RuntimeException) {
            // Nothing recorded yet: nothing to keep either.
        }
        opened.release()
    }

    private fun newRecorder(): MediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
    }

    private companion object {
        const val FOLDER = "chat-voice"
        const val FILE = "clip.m4a"
        const val SAMPLE_RATE = 16_000
        const val BIT_RATE = 32_000
        const val BACKSTOP_SECONDS = 2
        const val MILLIS = 1_000
        const val MAX_AMPLITUDE = 32_767f
    }
}
