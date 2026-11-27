package com.usesecuro.feature.assets.ui.detail

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.AssetValue
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewUsd = CurrencyCode("USD")

private val PreviewWallet = AssetGroup(
    id = "g1",
    name = "Brokerage",
    color = "#3B82F6",
    isSynced = false,
    institutionName = null,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val PreviewHouse = Asset(
    id = "a2",
    name = "Lake house",
    type = AssetType.REAL_ESTATE,
    currency = PreviewUsd,
    valuationMethod = ValuationMethod.MANUAL,
    units = null,
    groupId = null,
    currentValue = Money(BigDecimal("185000.00"), PreviewUsd),
    currentValuePrimary = Money(BigDecimal("185000.00"), PreviewUsd),
    gainLoss = Money(BigDecimal("15000.00"), PreviewUsd),
    purchaseDate = LocalDate(2021, 6, 1),
    purchasePrice = Money(BigDecimal("170000.00"), PreviewUsd),
    sellDate = null,
    sellPrice = null,
    growth = null,
    isArchived = false,
    ticker = null,
    lastPrice = null,
    isSynced = false,
    transactionCount = 0,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val PreviewHouseValues = listOf(
    AssetValue(
        "v3",
        "a2",
        Money(BigDecimal("185000.00"), PreviewUsd),
        LocalDate(2026, 9, 15),
        isFromRule = false,
        syncState = SyncState.SYNCED
    ),
    AssetValue(
        "v2",
        "a2",
        Money(BigDecimal("178500.00"), PreviewUsd),
        LocalDate(2025, 9, 15),
        isFromRule = false,
        syncState = SyncState.SYNCED
    ),
    AssetValue(
        "v1",
        "a2",
        Money(BigDecimal("170000.00"), PreviewUsd),
        LocalDate(2021, 6, 1),
        isFromRule = false,
        syncState = SyncState.SYNCED
    ),
)

private val PreviewStock = Asset(
    id = "a1",
    name = "Apple Inc.",
    type = AssetType.STOCK,
    currency = PreviewUsd,
    valuationMethod = ValuationMethod.MARKET_PRICE,
    units = BigDecimal("12"),
    groupId = "g1",
    currentValue = Money(BigDecimal("2754.00"), PreviewUsd),
    currentValuePrimary = Money(BigDecimal("2754.00"), PreviewUsd),
    gainLoss = Money(BigDecimal("354.00"), PreviewUsd),
    purchaseDate = LocalDate(2025, 3, 10),
    purchasePrice = Money(BigDecimal("2400.00"), PreviewUsd),
    sellDate = null,
    sellPrice = null,
    growth = null,
    isArchived = false,
    ticker = "AAPL",
    lastPrice = UnitPrice(BigDecimal("229.50"), PreviewUsd),
    averagePrice = UnitPrice(BigDecimal("200.00"), PreviewUsd),
    totalInvested = Money(BigDecimal("2400.00"), PreviewUsd),
    realizedGain = Money(BigDecimal("0.00"), PreviewUsd),
    isSynced = false,
    transactionCount = 2,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val PreviewTrades = listOf(
    AssetTrade(
        id = "t3",
        assetId = "a1",
        kind = TradeKind.SELL,
        quantity = BigDecimal("2"),
        price = UnitPrice(BigDecimal("201.00"), PreviewUsd),
        fee = Money(BigDecimal("1.00"), PreviewUsd),
        date = LocalDate(2026, 1, 1),
        notes = null,
        source = "manual",
        assetName = "Apple Inc.",
        ticker = "AAPL",
        logoUrl = null,
    ),
    AssetTrade(
        id = "t2",
        assetId = "a1",
        kind = TradeKind.BUY,
        quantity = BigDecimal("4"),
        price = UnitPrice(BigDecimal("210.25"), PreviewUsd),
        fee = Money(BigDecimal("1.00"), PreviewUsd),
        date = LocalDate(2026, 9, 15),
        notes = null,
        source = "manual",
        assetName = "Apple Inc.",
        ticker = "AAPL",
        logoUrl = null,
    ),
    AssetTrade(
        id = "t1",
        assetId = "a1",
        kind = TradeKind.BUY,
        quantity = BigDecimal("8"),
        price = UnitPrice(BigDecimal("194.88"), PreviewUsd),
        fee = Money(BigDecimal("0.00"), PreviewUsd),
        date = LocalDate(2025, 3, 10),
        notes = "Opening position",
        source = "manual",
        assetName = "Apple Inc.",
        ticker = "AAPL",
        logoUrl = null,
    ),
)

private val PreviewStockTrend = listOf(
    LocalDate(2025, 3, 10) to BigDecimal("1559.04"),
    LocalDate(2026, 1, 1) to BigDecimal("2010.00"),
    LocalDate(2026, 9, 15) to BigDecimal("2754.00"),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AssetDetailManualPreview() {
    SecuroTheme {
        AssetDetailScreen(
            uiState = AssetDetailUiState(
                isLoading = false,
                asset = PreviewHouse,
                values = PreviewHouseValues,
                wallets = listOf(PreviewWallet)
            ),
            onRefresh = {},
            onAddValue = { _, _ -> },
            onDeleteValue = {},
            onRefreshPrice = {},
            onDismissError = {},
            onOpenTrade = {},
            onMove = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetDetailManualNoHistoryPreview() {
    SecuroTheme {
        AssetDetailScreen(
            uiState = AssetDetailUiState(isLoading = false, asset = PreviewHouse),
            onRefresh = {},
            onAddValue = { _, _ -> },
            onDeleteValue = {},
            onRefreshPrice = {},
            onDismissError = {},
            onOpenTrade = {},
            onMove = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetDetailMarketPreview() {
    SecuroTheme {
        AssetDetailScreen(
            uiState = AssetDetailUiState(
                isLoading = false,
                asset = PreviewStock,
                wallet = PreviewWallet,
                trades = PreviewTrades,
                trend = PreviewStockTrend,
                wallets = listOf(PreviewWallet)
            ),
            onRefresh = {},
            onAddValue = { _, _ -> },
            onDeleteValue = {},
            onRefreshPrice = {},
            onDismissError = {},
            onOpenTrade = {},
            onMove = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetDetailMarketOfflinePreview() {
    SecuroTheme {
        AssetDetailScreen(
            uiState = AssetDetailUiState(
                isLoading = false,
                asset = PreviewStock,
                wallet = PreviewWallet,
                tradesFailed = true
            ),
            onRefresh = {},
            onAddValue = { _, _ -> },
            onDeleteValue = {},
            onRefreshPrice = {},
            onDismissError = {},
            onOpenTrade = {},
            onMove = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetDetailLoadingPreview() {
    SecuroTheme {
        AssetDetailScreen(
            uiState = AssetDetailUiState(),
            onRefresh = {},
            onAddValue = { _, _ -> },
            onDeleteValue = {},
            onRefreshPrice = {},
            onDismissError = {},
            onOpenTrade = {},
            onMove = {},
            onEdit = {},
            onBack = {},
        )
    }
}
