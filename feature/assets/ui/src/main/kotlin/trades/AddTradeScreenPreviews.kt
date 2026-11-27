package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetsError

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
        "Retirement",
        "#8B5CF6",
        isSynced = false,
        institutionName = null,
        syncState = SyncState.SYNCED,
        syncError = null
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AddTradePreview() {
    SecuroTheme {
        AddTradeScreen(
            uiState = AddTradeUiState(wallets = PreviewWallets),
            symbols = emptyList(),
            onSearch = {},
            onBuy = {},
            onSell = { _, _ -> },
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AddTradeSavingPreview() {
    SecuroTheme {
        AddTradeScreen(
            uiState = AddTradeUiState(wallets = PreviewWallets, isSaving = true),
            symbols = emptyList(),
            onSearch = {},
            onBuy = {},
            onSell = { _, _ -> },
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AddTradeErrorPreview() {
    SecuroTheme {
        AddTradeScreen(
            uiState = AddTradeUiState(
                wallets = PreviewWallets,
                error = AssetsError.REJECTED,
                errorDetail = "Unknown ticker: XYZQ"
            ),
            symbols = emptyList(),
            onSearch = {},
            onBuy = {},
            onSell = { _, _ -> },
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AddTradeOfflinePreview() {
    SecuroTheme {
        AddTradeScreen(
            uiState = AddTradeUiState(error = AssetsError.OFFLINE),
            symbols = emptyList(),
            onSearch = {},
            onBuy = {},
            onSell = { _, _ -> },
            onBack = {},
        )
    }
}
