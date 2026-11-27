package com.usesecuro.feature.assets.ui.shared

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class TradeFormRulesTest {

    private fun trade(kind: TradeKind) = AssetTrade(
        id = "t1",
        assetId = "a1",
        kind = kind,
        quantity = BigDecimal.ONE,
        price = UnitPrice(BigDecimal.TEN, CurrencyCode("USD")),
        fee = Money(BigDecimal.ZERO, CurrencyCode("USD")),
        date = LocalDate(2026, 11, 1),
        notes = null,
        source = "manual",
        assetName = null,
        ticker = null,
        logoUrl = null,
    )

    @Test
    fun aNewTradeCanBeABuyASellOrASplit() {
        assertEquals(listOf(TradeKind.BUY, TradeKind.SELL, TradeKind.SPLIT), formKinds(null))
    }

    @Test
    fun aSplitStaysASplitAndABuyOrSellStaysOneOfThem() {
        assertEquals(listOf(TradeKind.SPLIT), formKinds(trade(TradeKind.SPLIT)))
        assertEquals(listOf(TradeKind.BUY, TradeKind.SELL), formKinds(trade(TradeKind.BUY)))
    }

    @Test
    fun splitUnitsAreWholePositiveAndDifferent() {
        assertEquals(1 to 4, splitUnits(" 1", "4 "))
        assertEquals(10 to 1, splitUnits("10", "1"))
        assertNull(splitUnits("1", "1"))
        assertNull(splitUnits("0", "4"))
        assertNull(splitUnits("1.5", "3"))
        assertNull(splitUnits("", "4"))
    }
}
