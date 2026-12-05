package com.usesecuro.core.ui.form

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun PinnedSaveFormPreview() {
    SecuroTheme {
        PinnedSaveForm(saveText = "Save", onSave = {}) {
            Text("Name")
            Text("Target")
        }
    }
}
