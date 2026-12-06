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
            // Draws nothing: it only closes a form that is done (after the check above, on a save).
            CloseWhenDone(done = false, saved = false, onDone = {})
            Button(onClick = {}) { SaveLabel(text = "Save", saved = false) }
            Button(onClick = {}) { SaveLabel(text = "Save", saved = true) }
        }
    }
}
