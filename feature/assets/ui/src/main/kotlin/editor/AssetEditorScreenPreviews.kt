package com.usesecuro.feature.assets.ui.editor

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
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthRule
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.MarketQuote
import com.usesecuro.feature.assets.repositoryapi.MarketSymbol
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewUsd = CurrencyCode("USD")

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
    AssetGroup(
        "g2",
        "Property",
        "#10B981",
        isSynced = false,
        institutionName = null,
        syncState = SyncState.SYNCED,
        syncError = null
    ),
)

private val PreviewGrowthRule = GrowthRule(
    type = GrowthType.PERCENTAGE,
    rate = BigDecimal("3.5"),
    frequency = GrowthFrequency.YEARLY,
    startDate = LocalDate(2021, 6, 1),
)

private val PreviewGrowthAsset = Asset(
    id = "a2",
    name = "Lake house",
    type = AssetType.REAL_ESTATE,
    currency = PreviewUsd,
    valuationMethod = ValuationMethod.GROWTH_RULE,
    units = null,
    groupId = "g2",
    currentValue = Money(BigDecimal("195078.40"), PreviewUsd),
    currentValuePrimary = Money(BigDecimal("195078.40"), PreviewUsd),
    gainLoss = Money(BigDecimal("25078.40"), PreviewUsd),
    purchaseDate = LocalDate(2021, 6, 1),
    purchasePrice = Money(BigDecimal("170000.00"), PreviewUsd),
    sellDate = null,
    sellPrice = null,
    growth = PreviewGrowthRule,
    isArchived = false,
    ticker = null,
    lastPrice = null,
    isSynced = false,
    transactionCount = 0,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val PreviewQuote = MarketQuote(
    symbol = "AAPL",
    name = "Apple Inc.",
    exchange = "NASDAQ",
    price = UnitPrice(BigDecimal("229.50"), PreviewUsd),
    quoteType = "EQUITY",
    logoUrl = null,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AssetEditorNewPreview() {
    SecuroTheme {
        AssetEditorScreen(
            uiState = AssetEditorUiState(isLoading = false, isNew = true, wallets = PreviewWallets),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetEditorEditGrowthPreview() {
    SecuroTheme {
        AssetEditorScreen(
            uiState = AssetEditorUiState(
                isLoading = false,
                isNew = false,
                form = AssetForm(
                    name = "Lake house",
                    type = AssetType.REAL_ESTATE,
                    currency = "USD",
                    method = ValuationMethod.GROWTH_RULE,
                    groupId = "g2",
                    purchaseDate = LocalDate(2021, 6, 1),
                    purchasePrice = "170000.00",
                    growthType = GrowthType.PERCENTAGE,
                    growthRate = "3.5",
                    growthFrequency = GrowthFrequency.YEARLY,
                    growthStartDate = LocalDate(2021, 6, 1),
                ),
                wallets = PreviewWallets,
                asset = PreviewGrowthAsset,
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetEditorErrorsPreview() {
    SecuroTheme {
        AssetEditorScreen(
            uiState = AssetEditorUiState(
                isLoading = false,
                isNew = true,
                form = AssetForm(name = "", currentValue = "12,34,5"),
                wallets = PreviewWallets,
                errors = setOf(AssetFormError.NAME_REQUIRED, AssetFormError.INVALID_CURRENT_VALUE),
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetEditorNewMarketPreview() {
    SecuroTheme {
        AssetEditorScreen(
            uiState = AssetEditorUiState(
                isLoading = false,
                isNew = true,
                form = AssetForm(
                    name = "Apple Inc.",
                    type = AssetType.STOCK,
                    method = ValuationMethod.MARKET_PRICE,
                    groupId = "g1",
                    ticker = "AAPL",
                    exchange = "NASDAQ",
                    quantity = "10",
                ),
                wallets = PreviewWallets,
                quote = PreviewQuote,
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
            market = MarketCallbacks(
                symbols = listOf(MarketSymbol("AAPL", "Apple Inc.", "NASDAQ", "EQUITY")),
            ),
        )
    }
}

@PreviewLightDark
@Composable
private fun AssetEditorLoadingPreview() {
    SecuroTheme {
        AssetEditorScreen(
            uiState = AssetEditorUiState(isLoading = true, isNew = false),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
