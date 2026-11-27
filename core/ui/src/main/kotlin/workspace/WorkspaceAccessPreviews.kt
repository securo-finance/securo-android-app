package com.usesecuro.core.ui.workspace

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun ReadOnlyNoticePreview() {
    SecuroTheme { Surface { ReadOnlyNotice() } }
}
