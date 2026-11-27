package com.usesecuro.feature.assets.ui.importing

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.files.FileProblem
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.ImportOrder
import com.usesecuro.feature.assets.repositoryapi.ImportPreview
import com.usesecuro.feature.assets.repositoryapi.ImportResult
import com.usesecuro.feature.assets.repositoryapi.ImportRowError
import com.usesecuro.feature.assets.repositoryapi.ImportWarning
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewWallets = listOf(
    AssetGroup(
        "g1",
        "Brokerage",
        "#3B82F6",
        isSynced = false,
        institutionName = null,
        syncState = SyncState.SYNCED,
        syncError = null
    ),
)

private val PreviewOrders = listOf(
    ImportOrder(
        row = 2,
        ticker = "AAPL",
        date = LocalDate(2026, 9, 15),
        kind = TradeKind.BUY,
        quantity = BigDecimal("10"),
        price = BigDecimal("229.50"),
        fee = BigDecimal("1.00"),
        currency = "USD",
        name = "Apple Inc.",
        notes = null,
        externalId = null,
    ),
    ImportOrder(
        row = 3,
        ticker = "VWCE.DE",
        date = LocalDate(2026, 9, 1),
        kind = TradeKind.BUY,
        quantity = BigDecimal("3.5"),
        price = BigDecimal("128.1234"),
        fee = BigDecimal("0"),
        currency = "EUR",
        name = null,
        notes = null,
        externalId = null,
    ),
    ImportOrder(
        row = 4,
        ticker = "AAPL",
        date = LocalDate(2026, 9, 20),
        kind = TradeKind.SELL,
        quantity = BigDecimal("2"),
        price = BigDecimal("235.00"),
        fee = BigDecimal("1.00"),
        currency = "USD",
        name = null,
        notes = null,
        externalId = null,
    ),
)

private val PreviewImport = ImportPreview(
    orders = PreviewOrders,
    errors = listOf(
        ImportRowError(
            row = 5,
            reason = "invalid_date",
            ticker = "MSFT",
            detail = null
        )
    ),
    warnings = listOf(
        ImportWarning(
            ticker = "AAPL",
            reason = "orders_already_in_other_wallet",
            wallet = "Retirement"
        )
    ),
    csvColumns = emptyList(),
    parseError = null,
    holdingsCreated = 1,
    holdingsMatched = 1,
    skipped = 0,
)

private val PreviewNeedsMapping = ImportPreview(
    orders = emptyList(),
    errors = emptyList(),
    warnings = emptyList(),
    csvColumns = listOf("Symbol", "Trade date", "Shares", "Unit price", "Commission"),
    parseError = "Missing required columns",
    holdingsCreated = 0,
    holdingsMatched = 0,
    skipped = 0,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AssetImportStartPreview() {
    SecuroTheme {
        AssetImportScreen(
            uiState = AssetImportUiState(wallets = PreviewWallets),
            onPickFile = {},
            onSaveTemplate = {},
            onSelectWallet = {},
            onSelectDateFormat = {},
            onMapColumn = { _, _ -> },
            onPreview = {},
            onImport = {},
            onDismissMessage = {},
            onDone = {},
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetImportWorkingPreview() {
    SecuroTheme {
        AssetImportScreen(
            uiState = AssetImportUiState(
                fileName = "orders.csv",
                wallets = PreviewWallets,
                isWorking = true
            ),
            onPickFile = {},
            onSaveTemplate = {},
            onSelectWallet = {},
            onSelectDateFormat = {},
            onMapColumn = { _, _ -> },
            onPreview = {},
            onImport = {},
            onDismissMessage = {},
            onDone = {},
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetImportPreviewReadyPreview() {
    SecuroTheme {
        AssetImportScreen(
            uiState = AssetImportUiState(
                fileName = "orders.csv",
                walletId = "g1",
                wallets = PreviewWallets,
                preview = PreviewImport
            ),
            onPickFile = {},
            onSaveTemplate = {},
            onSelectWallet = {},
            onSelectDateFormat = {},
            onMapColumn = { _, _ -> },
            onPreview = {},
            onImport = {},
            onDismissMessage = {},
            onDone = {},
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetImportMappingPreview() {
    SecuroTheme {
        AssetImportScreen(
            uiState = AssetImportUiState(
                fileName = "broker-export.csv",
                mapping = mapOf("ticker" to "Symbol", "date" to "Trade date"),
                wallets = PreviewWallets,
                preview = PreviewNeedsMapping
            ),
            onPickFile = {},
            onSaveTemplate = {},
            onSelectWallet = {},
            onSelectDateFormat = {},
            onMapColumn = { _, _ -> },
            onPreview = {},
            onImport = {},
            onDismissMessage = {},
            onDone = {},
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetImportFileTooLargePreview() {
    SecuroTheme {
        AssetImportScreen(
            uiState = AssetImportUiState(
                fileName = "huge.csv",
                wallets = PreviewWallets,
                fileProblem = FileProblem.TOO_LARGE
            ),
            onPickFile = {},
            onSaveTemplate = {},
            onSelectWallet = {},
            onSelectDateFormat = {},
            onMapColumn = { _, _ -> },
            onPreview = {},
            onImport = {},
            onDismissMessage = {},
            onDone = {},
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetImportDonePreview() {
    SecuroTheme {
        AssetImportScreen(
            uiState = AssetImportUiState(
                fileName = "orders.csv",
                wallets = PreviewWallets,
                preview = PreviewImport,
                result = ImportResult(
                    imported = 3,
                    skipped = 1,
                    holdingsCreated = 1,
                    holdingsMatched = 1,
                    errors = emptyList()
                )
            ),
            onPickFile = {},
            onSaveTemplate = {},
            onSelectWallet = {},
            onSelectDateFormat = {},
            onMapColumn = { _, _ -> },
            onPreview = {},
            onImport = {},
            onDismissMessage = {},
            onDone = {},
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetImportViewerPreview() {
    SecuroTheme {
        AssetImportScreen(
            uiState = AssetImportUiState(wallets = PreviewWallets, canWrite = false),
            onPickFile = {},
            onSaveTemplate = {},
            onSelectWallet = {},
            onSelectDateFormat = {},
            onMapColumn = { _, _ -> },
            onPreview = {},
            onImport = {},
            onDismissMessage = {},
            onDone = {},
            onOpenHistory = {},
            onBack = {},
        )
    }
}
