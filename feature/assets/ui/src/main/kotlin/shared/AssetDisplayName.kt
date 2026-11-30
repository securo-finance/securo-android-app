package com.usesecuro.feature.assets.ui.shared

import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod

/**
 * Tesouro Direto bonds carry an internal symbol (`TD:<hash>:<maturity>`, e.g.
 * `TD:B13464D8:2030-12-15`) that means nothing to a person; like the web, they show their name instead.
 */
internal object TesouroDireto {
    private const val SYMBOL_PREFIX = "TD:"

    /** The product name the web shows under a bond; a brand, so it isn't translated. */
    const val LABEL = "Tesouro Direto"

    fun isBond(symbol: String?): Boolean = symbol?.startsWith(SYMBOL_PREFIX) == true
}

/** A market symbol as people read it: a bond's [name] (when it has one), any other symbol itself. */
internal fun displaySymbol(symbol: String, name: String?): String =
    if (TesouroDireto.isBond(symbol)) name?.takeIf { it.isNotBlank() } ?: symbol else symbol

/** The symbol to show next to a name, or `null` for a bond, whose symbol is internal. */
internal fun visibleTicker(ticker: String?): String? = ticker?.takeUnless { TesouroDireto.isBond(it) }

/** The asset's title in lists: a market-priced holding's ticker, a bond's or any other asset's name. */
internal val Asset.displayName: String
    get() = visibleTicker(ticker)?.takeIf { valuationMethod == ValuationMethod.MARKET_PRICE } ?: name

/** Whether the asset is a Tesouro Direto bond. */
internal val Asset.isTesouroBond: Boolean
    get() = TesouroDireto.isBond(ticker)
