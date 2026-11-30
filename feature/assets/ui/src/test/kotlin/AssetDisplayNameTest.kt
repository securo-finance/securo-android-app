package com.usesecuro.feature.assets.ui.shared

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AssetDisplayNameTest {

    private val brl = CurrencyCode("BRL")

    private fun asset(name: String, ticker: String?, method: ValuationMethod = ValuationMethod.MARKET_PRICE) = Asset(
        id = "a1",
        name = name,
        type = AssetType.INVESTMENT,
        currency = brl,
        valuationMethod = method,
        units = BigDecimal.ONE,
        groupId = null,
        currentValue = null,
        currentValuePrimary = null,
        gainLoss = null,
        purchaseDate = null,
        purchasePrice = null,
        sellDate = null,
        sellPrice = null,
        growth = null,
        isArchived = false,
        ticker = ticker,
        lastPrice = null,
        isSynced = false,
        transactionCount = 0,
        syncState = SyncState.SYNCED,
        syncError = null,
    )

    @Test
    fun aTesouroBondShowsItsNameNotItsInternalSymbol() {
        val bond = asset("Tesouro Educa+ 2030", "TD:B13464D8:2030-12-15")
        assertTrue(bond.isTesouroBond)
        assertEquals("Tesouro Educa+ 2030", bond.displayName)
    }

    @Test
    fun aMarketHoldingShowsItsTicker() {
        val apple = asset("Apple Inc.", "AAPL")
        assertFalse(apple.isTesouroBond)
        assertEquals("AAPL", apple.displayName)
    }

    @Test
    fun aManualAssetShowsItsName() {
        assertEquals("Lake house", asset("Lake house", null, ValuationMethod.MANUAL).displayName)
        assertEquals("Lake house", asset("Lake house", "LAKE", ValuationMethod.MANUAL).displayName)
    }

    @Test
    fun onlyTheTdPrefixMarksABond() {
        assertTrue(TesouroDireto.isBond("TD:ABC:2029-01-01"))
        assertFalse(TesouroDireto.isBond("TDOC"))
        assertFalse(TesouroDireto.isBond("td:abc"))
        assertFalse(TesouroDireto.isBond(null))
    }

    @Test
    fun aBondSymbolReadsAsItsNameAndFallsBackToTheSymbol() {
        assertEquals("Tesouro IPCA+ 2035", displaySymbol("TD:X:2035-05-15", "Tesouro IPCA+ 2035"))
        assertEquals("TD:X:2035-05-15", displaySymbol("TD:X:2035-05-15", null))
        assertEquals("TD:X:2035-05-15", displaySymbol("TD:X:2035-05-15", " "))
        assertEquals("AAPL", displaySymbol("AAPL", "Apple Inc."))
    }

    @Test
    fun aBondHasNoVisibleTicker() {
        assertNull(visibleTicker("TD:X:2035-05-15"))
        assertNull(visibleTicker(null))
        assertEquals("AAPL", visibleTicker("AAPL"))
    }
}
