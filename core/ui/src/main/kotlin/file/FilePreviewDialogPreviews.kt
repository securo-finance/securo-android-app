package com.usesecuro.core.ui.file

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun FilePreviewLoadingPreview() {
    SecuroTheme {
        FilePreviewContent(title = "INV-0042.pdf", pages = emptyList(), isLoading = true, onClose = {})
    }
}

@PreviewLightDark
@Composable
private fun FilePreviewFailedPreview() {
    SecuroTheme {
        FilePreviewContent(title = "INV-0042.pdf", pages = emptyList(), isLoading = false, onClose = {})
    }
}

@PreviewLightDark
@Composable
private fun FilePreviewDialogPreview() {
    SecuroTheme {
        FilePreviewDialog(title = "INV-0042.pdf", pages = emptyList(), isLoading = false, onClose = {})
    }
}
