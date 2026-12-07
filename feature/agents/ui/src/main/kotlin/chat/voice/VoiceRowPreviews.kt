package com.usesecuro.feature.agents.ui.chat.voice

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

private val previewLevels = listOf(
    0.1f, 0.2f, 0.45f, 0.7f, 0.5f, 0.3f, 0.6f, 0.85f, 0.55f, 0.25f, 0.15f, 0.4f, 0.65f, 0.9f, 0.6f, 0.35f,
    0.2f, 0.5f, 0.75f, 0.45f,
)

@PreviewLightDark
@Composable
private fun VoiceRowPreview() {
    SecuroTheme {
        Surface {
            Column {
                VoiceRow(VoiceUi(available = true, phase = VoicePhase.RECORDING, seconds = 7, levels = previewLevels), onStop = {}, onCancel = {})
                VoiceRow(VoiceUi(available = true, phase = VoicePhase.TRANSCRIBING), onStop = {}, onCancel = {})
            }
        }
    }
}
