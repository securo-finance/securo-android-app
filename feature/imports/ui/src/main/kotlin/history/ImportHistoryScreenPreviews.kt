package com.usesecuro.feature.imports.ui.history

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.imports.repositoryapi.ImportLog
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import java.math.BigDecimal

private val previewLogs = listOf(
    ImportLog(
        id = "log-1",
        accountId = "checking",
        accountName = "Checking",
        currency = "USD",
        fileName = "october-statement.csv",
        format = "csv",
        transactionCount = 42,
        totalCredit = BigDecimal("2800.00"),
        totalDebit = BigDecimal("1534.72"),
        createdAt = 1_793_000_000_000,
    ),
    ImportLog(
        id = "log-2",
        accountId = null,
        accountName = null,
        currency = null,
        fileName = "card.ofx",
        format = "ofx",
        transactionCount = 12,
        totalCredit = BigDecimal("0"),
        totalDebit = BigDecimal("380.10"),
        createdAt = 1_790_000_000_000,
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ImportHistoryListPreview() {
    SecuroTheme {
        ImportHistoryScreen(
            uiState = ImportHistoryUiState(
                logs = previewLogs,
                primaryCurrency = "USD",
                undoing = "log-2"
            ),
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
private fun ImportHistoryEmptyPreview() {
    SecuroTheme {
        ImportHistoryScreen(
            ImportHistoryUiState(logs = emptyList()),
            onRefresh = {},
            onRetry = {},
            onUndo = {},
            onDismissMessage = {},
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun ImportHistoryLoadingPreview() {
    SecuroTheme {
        ImportHistoryScreen(
            ImportHistoryUiState(),
            onRefresh = {},
            onRetry = {},
            onUndo = {},
            onDismissMessage = {},
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun ImportHistoryErrorPreview() {
    SecuroTheme {
        ImportHistoryScreen(
            ImportHistoryUiState(error = ImportsError.OFFLINE),
            onRefresh = {},
            onRetry = {},
            onUndo = {},
            onDismissMessage = {},
            onBack = {})
    }
}
