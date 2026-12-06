package com.usesecuro.feature.connections.ui.settings

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettings
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.PayeeSource

private val previewSettings = ConnectionSettings(
    connection = BankConnection(
        "c1",
        "simplefin",
        "Family",
        institutionCount = 1,
        status = ConnectionStatus.ACTIVE,
        lastSyncAt = null
    ),
    displayName = "Family",
    institutionName = "First Credit Union",
    payeeSource = PayeeSource.MERCHANT,
    importPending = false,
    syncAssets = true,
    supportsAssetSync = true,
)

@Composable
private fun Preview(uiState: ConnectionSettingsUiState) {
    SecuroTheme {
        ConnectionSettingsScreen(
            uiState = uiState,
            actions = ConnectionSettingsActions(),
            onBack = {})
    }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ConnectionSettingsPreview() {
    Preview(
        ConnectionSettingsUiState(
            current = previewSettings,
            form = previewSettings.toForm().copy(importPending = true),
            failure = ConnectionsError.OFFLINE,
        ),
    )
}

@PreviewLightDark
@Composable
private fun ConnectionSettingsLoadingPreview() {
    Preview(ConnectionSettingsUiState())
}

@PreviewLightDark
@Composable
private fun ConnectionSettingsErrorPreview() {
    Preview(ConnectionSettingsUiState(loadError = ConnectionsError.NOT_FOUND))
}
