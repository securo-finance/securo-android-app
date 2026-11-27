package com.usesecuro.feature.invoices.ui.settings

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.IssuerTaxId

private val previewSettings = InvoiceSettings(
    preset = InvoicePreset.DOCUMENT,
    documentRequired = true,
    numberPrefix = "INV-",
    nextNumber = 43,
    issuerDisplayName = "Contoso Studio",
    paymentDetails = "IBAN DE89 3704 0044 0532 0130 00",
    accentColor = "#4F46E5",
)

private val previewIssuer = IssuerProfile(
    "Contoso Studio GmbH",
    "Hauptstr. 1, 10115 Berlin",
    "de",
    listOf(IssuerTaxId("vat", "DE123456789"))
)

private val noActions = SettingsActions(
    onFormChange = {},
    onPreset = {},
    onSave = {},
    onRetry = {},
    onPickLogo = {},
    onRemoveLogo = {},
    onDismissMessage = {},
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun InvoiceSettingsScreenPreview() {
    SecuroTheme {
        InvoiceSettingsScreen(
            uiState = InvoiceSettingsUiState(
                form = InvoiceSettingsForm.from(previewSettings, previewIssuer),
                settings = previewSettings,
                issuer = previewIssuer,
                isLoading = false,
            ),
            logo = LogoState(),
            actions = noActions,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun InvoiceSettingsErrorPreview() {
    SecuroTheme {
        InvoiceSettingsScreen(
            InvoiceSettingsUiState(
                isLoading = false,
                loadError = InvoicesError.OFFLINE
            ), LogoState(), noActions, onBack = {})
    }
}
