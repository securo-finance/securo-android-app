package com.usesecuro.feature.assets.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.PortfolioAsset
import com.usesecuro.feature.assets.repositoryapi.PortfolioPoint
import com.usesecuro.feature.assets.repositoryapi.PortfolioTrend
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.ui.trades.TradesUiState
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewUsd = CurrencyCode("USD")

private val PreviewBroker = AssetGroup(
    id = "g1",
    name = "Brokerage",
    color = "#3B82F6",
    isSynced = false,
    institutionName = null,
    syncState = SyncState.SYNCED,
    syncError = null,
)

internal val PreviewStock = Asset(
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
    isSynced = false,
    transactionCount = 2,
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
    syncState = SyncState.PENDING_UPDATE,
    syncError = null,
)

private val PreviewCar = Asset(
    id = "a3",
    name = "Old hatchback",
    type = AssetType.VEHICLE,
    currency = PreviewUsd,
    valuationMethod = ValuationMethod.MANUAL,
    units = null,
    groupId = null,
    currentValue = Money(BigDecimal("4200.00"), PreviewUsd),
    currentValuePrimary = Money(BigDecimal("4200.00"), PreviewUsd),
    gainLoss = Money(BigDecimal("-7800.00"), PreviewUsd),
    purchaseDate = LocalDate(2018, 2, 20),
    purchasePrice = Money(BigDecimal("12000.00"), PreviewUsd),
    sellDate = LocalDate(2026, 8, 30),
    sellPrice = Money(BigDecimal("4200.00"), PreviewUsd),
    growth = null,
    isArchived = false,
    ticker = null,
    lastPrice = null,
    isSynced = false,
    transactionCount = 0,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val PreviewHoldings = Holdings(
    total = Money(BigDecimal("187754.00"), PreviewUsd),
    activeCount = 2,
    wallets = listOf(
        WalletSection(
            PreviewBroker,
            listOf(PreviewStock),
            Money(BigDecimal("2754.00"), PreviewUsd)
        )
    ),
    ungrouped = listOf(PreviewHouse),
    sold = listOf(PreviewCar),
    archived = emptyList(),
    shares = mapOf("a1" to 0.0147, "a2" to 0.9853),
)

private val PreviewPortfolio = PortfolioTrend(
    assets = listOf(
        PortfolioAsset("a1", "Apple Inc.", AssetType.STOCK, "g1"),
        PortfolioAsset("a2", "Lake house", AssetType.REAL_ESTATE, null),
    ),
    points = listOf(
        PortfolioPoint(
            LocalDate(2026, 7, 1),
            mapOf("a1" to BigDecimal("2500"), "a2" to BigDecimal("184000")),
            BigDecimal("186500")
        ),
        PortfolioPoint(
            LocalDate(2026, 8, 1),
            mapOf("a1" to BigDecimal("2620"), "a2" to BigDecimal("184500")),
            BigDecimal("187120")
        ),
        PortfolioPoint(
            LocalDate(2026, 9, 1),
            mapOf("a1" to BigDecimal("2754"), "a2" to BigDecimal("185000")),
            BigDecimal("187754")
        ),
    ),
    total = Money(BigDecimal("187754.00"), PreviewUsd),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AssetsLoadedPreview() {
    SecuroTheme {
        AssetsScreen(
            uiState = AssetsUiState(
                holdings = PreviewHoldings,
                portfolio = PreviewPortfolio,
                groups = listOf(PreviewBroker)
            ),
            tradesState = TradesUiState(trades = emptyList()),
            tradeActions = TradeActions(),
            onRefresh = {},
            onShowArchived = {},
            onSaveWallet = { _, _, _ -> },
            onDeleteWallet = {},
            onDiscard = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetsEmptyPreview() {
    SecuroTheme {
        AssetsScreen(
            uiState = AssetsUiState(
                holdings = Holdings(
                    total = Money(BigDecimal("0.00"), PreviewUsd),
                    activeCount = 0,
                    wallets = emptyList(),
                    ungrouped = emptyList(),
                    sold = emptyList(),
                    archived = emptyList(),
                ),
            ),
            tradesState = TradesUiState(trades = emptyList()),
            tradeActions = TradeActions(),
            onRefresh = {},
            onShowArchived = {},
            onSaveWallet = { _, _, _ -> },
            onDeleteWallet = {},
            onDiscard = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetsLoadingPreview() {
    SecuroTheme {
        AssetsScreen(
            uiState = AssetsUiState(),
            tradesState = TradesUiState(),
            tradeActions = TradeActions(),
            onRefresh = {},
            onShowArchived = {},
            onSaveWallet = { _, _, _ -> },
            onDeleteWallet = {},
            onDiscard = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}
