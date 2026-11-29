package com.usesecuro.core.ui.preview

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark

@PreviewLightDark
@Composable
private fun ScreenshotSectionBarPreview() {
    ScreenshotSectionBar(selected = ScreenshotSection.BUDGETS) { contentModifier ->
        Surface(contentModifier) {}
    }
}
