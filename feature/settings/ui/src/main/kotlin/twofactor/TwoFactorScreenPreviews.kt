package com.usesecuro.feature.settings.ui.twofactor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.settings.repositoryapi.TwoFactorSetup

@PreviewLightDark
@LargeTextPreview
@Composable
private fun TwoFactorIntroPreview() {
    SecuroTheme {
        TwoFactorScreen(
            TwoFactorUiState(isLoading = false, fingerprintEnabled = true),
            TwoFactorActions(),
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun TwoFactorSetupPreview() {
    val setup = TwoFactorSetup(
        "PREVIEWSECRETKEY",
        "otpauth://totp/Securo:alex@example.com?secret=PREVIEWSECRETKEY&issuer=Securo"
    )
    SecuroTheme {
        TwoFactorScreen(
            TwoFactorUiState(isLoading = false, setup = setup),
            TwoFactorActions(),
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun TwoFactorEnabledPreview() {
    SecuroTheme {
        TwoFactorScreen(
            TwoFactorUiState(isLoading = false, enabled = true),
            TwoFactorActions(),
            onBack = {})
    }
}
