package com.usesecuro.feature.assets.ui.importing

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.assets.repositoryapi.AssetImportLog

private val PreviewLogs = listOf(
    AssetImportLog("l1", "broker-2026.csv", "csv", orderCount = 42, createdAt = 1_793_000_000_000),
    AssetImportLog("l2", "orders-march.csv", "csv", orderCount = 1, createdAt = 1_790_000_000_000),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AssetImportHistoryPreview() {
    SecuroTheme {
        AssetImportHistoryScreen(
            uiState = AssetImportHistoryUiState(logs = PreviewLogs, undoing = "l2"),
            onRefresh = {},
            onRetry = {},
            onUndo = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetImportHistoryEmptyPreview() {
    SecuroTheme {
        AssetImportHistoryScreen(
            uiState = AssetImportHistoryUiState(logs = emptyList()),
            onRefresh = {},
            onRetry = {},
            onUndo = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}
