package com.usesecuro.feature.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun DeleteAccountDialogPreview() {
    SecuroTheme {
        DeleteAccountDialog(email = "ana@example.com", serverHost = "securo.lan", onSignOut = {}, onDismiss = {})
    }
}
