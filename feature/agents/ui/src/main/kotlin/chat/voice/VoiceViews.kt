package com.usesecuro.feature.agents.ui.chat.voice

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerContainer
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.agents.ui.R
import kotlin.time.Duration

/**
 * The composer while a message is spoken: discard at the start, the live wave and the time in
 * the middle, done at the end where Send sits, so the thumb that will send it stops it. While the
 * clip is read the wave gives way to "Transcribing…"; discard still works, done waits.
 */
@Composable
internal fun VoiceRow(voice: VoiceUi, onStop: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val recording = voice.phase == VoicePhase.RECORDING
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = dims.spacing.xs, end = dims.spacing.s, top = dims.spacing.s, bottom = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        IconButton(onClick = onCancel) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_agents_ui_voice_cancel))
        }
        Surface(
            modifier = Modifier.weight(1f).heightIn(min = dims.layout.minTouchTarget),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(horizontal = dims.spacing.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                if (recording) {
                    RecordingDot()
                    Text(
                        elapsed(voice.seconds),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Wave(voice.levels, Modifier.weight(1f).height(dims.component.voiceWaveHeight))
                } else {
                    Transcribing(Modifier.weight(1f))
                }
            }
        }
        Box(Modifier.padding(start = dims.spacing.xs)) {
            FilledIconButton(onClick = onStop, enabled = recording) {
                Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.feature_agents_ui_voice_stop))
            }
        }
    }
}

/** A red dot that breathes while the microphone is on, the sign every recorder uses. */
@Composable
private fun RecordingDot() {
    val pulse by rememberInfiniteTransition(label = "voice-dot").animateFloat(
        initialValue = 1f,
        targetValue = PULSE_LOW_ALPHA,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
        label = "voice-dot-alpha",
    )
    Box(
        Modifier
            .size(MaterialTheme.dims.component.voiceDot)
            .alpha(pulse)
            .background(MaterialTheme.colorScheme.error, CircleShape),
    )
}

/**
 * The microphone's level over the last seconds, newest at the end: seeing it move is how one knows
 * the phone hears them, before the wait for the text.
 */
@Composable
private fun Wave(levels: List<Float>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val quiet = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val slot = size.width / VoiceInput.WAVE_BARS
        val bar = slot * BAR_SHARE
        val radius = CornerRadius(bar / 2, bar / 2)
        // Readings fill from the end: the newest is always by the time and the done button's side.
        val start = VoiceInput.WAVE_BARS - levels.size
        repeat(VoiceInput.WAVE_BARS) { index ->
            val level = levels.getOrNull(index - start)
            val height = (size.height * (level ?: 0f)).coerceAtLeast(bar)
            drawRoundRect(
                color = if (level == null) quiet else color,
                topLeft = Offset(index * slot + (slot - bar) / 2, (size.height - height) / 2),
                size = Size(bar, height),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun Transcribing(modifier: Modifier = Modifier) {
    val text = stringResource(R.string.feature_agents_ui_voice_transcribing)
    ShimmerContainer(modifier.semantics { liveRegion = LiveRegionMode.Polite }, showAfter = Duration.ZERO) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal val VoiceProblem.messageRes: Int
    get() = when (this) {
        VoiceProblem.NO_MICROPHONE -> R.string.feature_agents_ui_voice_no_microphone
        VoiceProblem.EMPTY -> R.string.feature_agents_ui_voice_empty
        VoiceProblem.FAILED -> R.string.feature_agents_ui_voice_failed
        VoiceProblem.OFF -> R.string.feature_agents_ui_voice_off
    }

/** `m:ss`, like a recorder's clock. */
internal fun elapsed(seconds: Int): String =
    "${seconds / SECONDS_PER_MINUTE}:${(seconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')}"

/** The microphone in the field, for when voice input is on in the workspace. */
@Composable
internal fun MicButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Icons.Rounded.Mic,
            contentDescription = stringResource(R.string.feature_agents_ui_voice_start),
        )
    }
}

private const val PULSE_MILLIS = 700
private const val PULSE_LOW_ALPHA = 0.3f
private const val BAR_SHARE = 0.55f
private const val SECONDS_PER_MINUTE = 60
