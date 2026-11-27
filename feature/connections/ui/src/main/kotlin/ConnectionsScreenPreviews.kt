package com.usesecuro.feature.connections.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError

private val previewProviders = listOf(
    BankProvider(
        "simplefin",
        "SimpleFIN",
        ConnectFlow.TOKEN,
        configured = true,
        supportsAssetSync = true
    ),
    BankProvider(
        "enable_banking",
        "Enable Banking",
        ConnectFlow.OAUTH,
        configured = true,
        supportsAssetSync = false
    ),
).associateBy { it.name }

private val previewConnections = listOf(
    BankConnection(
        "c1",
        "enable_banking",
        "Nordea",
        institutionCount = 0,
        status = ConnectionStatus.ACTIVE,
        lastSyncAt = 1_793_000_000_000
    ),
    BankConnection(
        "c2",
        "simplefin",
        "SimpleFIN",
        institutionCount = 3,
        status = ConnectionStatus.ERROR,
        lastSyncAt = null
    ),
    BankConnection(
        "c3",
        "enable_banking",
        "OP",
        institutionCount = 0,
        status = ConnectionStatus.EXPIRED,
        lastSyncAt = 1_790_000_000_000
    ),
)

@Composable
private fun Preview(uiState: ConnectionsUiState) {
    SecuroTheme {
        ConnectionsScreen(
            uiState = uiState,
            onRefresh = {},
            onRetry = {},
            onConnect = {},
            onSync = {},
            onReconnect = {},
            onDisconnect = {},
            onOpenSettings = {},
            onOpenWeb = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ConnectionsListPreview() {
    Preview(
        ConnectionsUiState(
            connections = previewConnections,
            providers = previewProviders,
            busyId = "c1",
            webUrl = "https://securo.example/accounts"
        )
    )
}

@PreviewLightDark
@Composable
private fun ConnectionsEmptyPreview() {
    Preview(ConnectionsUiState(connections = emptyList()))
}

@PreviewLightDark
@Composable
private fun ConnectionsErrorPreview() {
    Preview(ConnectionsUiState(error = ConnectionsError.OFFLINE))
}
