package com.usesecuro.feature.assets.ui.navigation

import com.usesecuro.core.ui.transition.ContainerTransform
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.assets.navigation.AssetEditorKey
import com.usesecuro.feature.assets.navigation.AssetImportHistoryKey
import com.usesecuro.feature.assets.navigation.AssetImportKey
import com.usesecuro.feature.assets.ui.importing.AssetImportHistoryRoute
import com.usesecuro.feature.assets.ui.importing.AssetImportRoute
import com.usesecuro.feature.assets.navigation.AssetsKey
import com.usesecuro.feature.assets.navigation.AddTradeKey
import com.usesecuro.feature.assets.navigation.BenchmarkSearchKey
import com.usesecuro.feature.assets.ui.performance.BenchmarkSearchRoute
import com.usesecuro.feature.assets.navigation.TradeEditorKey
import com.usesecuro.feature.assets.ui.trades.AddTradeRoute
import com.usesecuro.feature.assets.ui.trades.TradeEditorRoute
import com.usesecuro.feature.assets.ui.AssetsRoute
import com.usesecuro.feature.assets.ui.detail.AssetDetailRoute
import com.usesecuro.feature.assets.ui.editor.AssetEditorRoute

/**
 * Registers the asset screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.assetsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<AssetsKey> {
        AssetsRoute(onNavigate = navigate, onBack = back)
    }
    // An asset's detail grows out of its row or tile in Wealth, so the eye keeps the holding it
    // tapped; opened from anywhere else, it slides in as usual.
    entry<AssetDetailKey>(
        metadata = { key -> ContainerTransform.target(ContainerTransform.asset(key.assetId)) },
    ) { key ->
        AssetDetailRoute(
            assetId = key.assetId,
            onEdit = { navigate(AssetEditorKey(key.assetId)) },
            onOpenTrade = { tradeId -> navigate(TradeEditorKey(key.assetId, tradeId)) },
            onBack = back,
        )
    }
    entry<AssetImportKey> {
        AssetImportRoute(onDone = back, onOpenHistory = { navigate(AssetImportHistoryKey) }, onBack = back)
    }
    entry<AssetImportHistoryKey> {
        AssetImportHistoryRoute(onBack = back)
    }
    entry<BenchmarkSearchKey> { BenchmarkSearchRoute(onDone = back) }
    entry<AddTradeKey> {
        AddTradeRoute(onDone = back, onBack = back)
    }
    // An existing trade's editor grows out of its row (the asset's detail or Wealth's Transactions);
    // a new trade has no row to grow from and slides in.
    entry<TradeEditorKey>(
        metadata = { key -> key.tradeId?.let { ContainerTransform.target(ContainerTransform.trade(it)) } ?: emptyMap() },
    ) { key ->
        TradeEditorRoute(assetId = key.assetId, tradeId = key.tradeId, onDone = back, onBack = back)
    }
    entry<AssetEditorKey> { key ->
        AssetEditorRoute(assetId = key.assetId, groupId = key.groupId, onDone = back, onDeleted = back, onBack = back)
    }
}
