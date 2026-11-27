package com.usesecuro.core.designsystem.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark

@PreviewLightDark
@Preview(fontScale = 2f)
@Composable
private fun ScaleLimitsPreview() {
    SecuroTheme {
        Surface {
            Column {
                Text("Phone setting", style = MaterialTheme.typography.titleMedium)
                CappedFontScale { Text("Capped", style = MaterialTheme.typography.titleMedium) }
                AtDefaultSize { Text("Default size", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
