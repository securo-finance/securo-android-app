package com.usesecuro.core.designsystem.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.PreviewLightDark

@PreviewLightDark
@Composable
private fun AccentThemePreview() {
    SecuroTheme {
        AccentTheme(accent = Color(0xFF10B981)) {
            Surface {
                Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s), verticalAlignment = Alignment.CenterVertically, modifier = Modifier) {
                    Button(onClick = {}) { Text("Save") }
                    FilledTonalButton(onClick = {}) { Text("Tonal") }
                    SecuroSwitch(checked = true, onCheckedChange = {})
                }
            }
        }
    }
}
