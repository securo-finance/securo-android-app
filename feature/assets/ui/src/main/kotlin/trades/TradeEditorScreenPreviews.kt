package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewUsd = CurrencyCode("USD")

private val PreviewTrade = AssetTrade(
    id = "t1",
    assetId = "a1",
    kind = TradeKind.BUY,
    quantity = BigDecimal("10"),
    price = UnitPrice(BigDecimal("150.25"), PreviewUsd),
    fee = Money(BigDecimal("1.00"), PreviewUsd),
    date = LocalDate(2026, 9, 12),
    notes = "Monthly buy",
    source = "manual",
    assetName = "Apple Inc.",
    ticker = "AAPL",
    logoUrl = null,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun TradeEditorEditPreview() {
    SecuroTheme {
        TradeEditorScreen(
            uiState = TradeEditorUiState(
                isNew = false,
                isLoading = false,
                assetName = "Apple Inc.",
                currency = "USD",
                trade = PreviewTrade
            ),
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TradeEditorNewPreview() {
    SecuroTheme {
        TradeEditorScreen(
            uiState = TradeEditorUiState(
                isNew = true,
                isLoading = false,
                assetName = "Apple Inc.",
                currency = "USD"
            ),
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TradeEditorErrorPreview() {
    SecuroTheme {
        TradeEditorScreen(
            uiState = TradeEditorUiState(
                isNew = false,
                isLoading = false,
                assetName = "Apple Inc.",
                currency = "USD",
                error = AssetsError.OFFLINE
            ),
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
