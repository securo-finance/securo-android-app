package com.usesecuro.core.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SectionHeadingPreview() {
    SecuroTheme {
        SectionHeading("Manual accounts")
    }
}
