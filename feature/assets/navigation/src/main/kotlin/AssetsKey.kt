package com.usesecuro.feature.assets.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the holdings list. Other features navigate here with this key. */
@Serializable
data object AssetsKey : NavKey

/** Opens one holding: its value, chart and value history. */
@Serializable
data class AssetDetailKey(val assetId: String) : NavKey

/** Imports buys and sells from a broker's file. */
@Serializable
data object AssetImportKey : NavKey

/** Past broker order imports, each with Undo. */
@Serializable
data object AssetImportHistoryKey : NavKey

/** Opens the asset form: a new asset when [assetId] is `null`, optionally in wallet [groupId]. */
@Serializable
data class AssetEditorKey(val assetId: String? = null, val groupId: String? = null) : NavKey

/** Opens "Add transaction": a buy (a ticker, found or created in a wallet) or a sell of a holding. */
@Serializable
data object AddTradeKey : NavKey

/** Opens a holding's buy or sell form: a new one when [tradeId] is `null`. */
@Serializable
data class TradeEditorKey(val assetId: String, val tradeId: String? = null) : NavKey

/** Securo 0.23: find an index, ETF, stock or crypto to compare the portfolio with. */
@Serializable
data object BenchmarkSearchKey : NavKey
