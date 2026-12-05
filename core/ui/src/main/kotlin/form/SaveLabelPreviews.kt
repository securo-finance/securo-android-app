package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SaveLabelPreview() {
    SecuroTheme {
        Column {
            Button(onClick = {}) { SaveLabel(text = "Save", saved = false) }
            Button(onClick = {}) { SaveLabel(text = "Save", saved = true) }
        }
    }
}
