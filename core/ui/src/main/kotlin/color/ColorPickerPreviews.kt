package com.usesecuro.core.ui.color

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

private val SamplePresets = listOf("#EF4444", "#F59E0B", "#22C55E", "#3B82F6", "#8B5CF6", "#EC4899")

@PreviewLightDark
@Composable
private fun ColorSwatchPickerPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ColorSwatchPicker(
                presets = SamplePresets,
                selected = "#14B8A6",
                onSelect = {},
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun ColorSpectrumSheetPreview() {
    SecuroTheme {
        ColorSpectrumSheet(initial = "#3B82F6", onPick = {}, onDismiss = {})
    }
}
