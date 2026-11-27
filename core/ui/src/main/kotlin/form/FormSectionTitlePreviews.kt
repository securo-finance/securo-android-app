package com.usesecuro.core.ui.form

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun FormSectionTitlePreview() {
    SecuroTheme {
        FormSectionTitle("Color")
    }
}
