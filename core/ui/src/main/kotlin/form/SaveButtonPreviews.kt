package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SaveButtonPreview() {
    SecuroTheme {
        Column {
            SaveButton(text = "Save", missing = listOf("Category", "Monthly limit"), onSave = {})
        }
    }
}
