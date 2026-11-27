package com.usesecuro.core.ui.money

import com.usesecuro.core.model.CurrencyCode
import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitPriceFormatTest {

    private val usd = CurrencyCode("USD")

    @Test
    fun keepsTheMarketsDecimalsUpToEight() {
        assertEquals("$0.00001234", formatUnitPrice(BigDecimal("0.00001234"), usd, Locale.US))
        assertEquals("$227.1234", formatUnitPrice(BigDecimal("227.1234"), usd, Locale.US))
        assertEquals("$0.12345679", formatUnitPrice(BigDecimal("0.123456789"), usd, Locale.US))
        // Float noise from the quote provider.
        assertEquals("$331.70", formatUnitPrice(BigDecimal("331.70001221"), usd, Locale.US))
    }

    @Test
    fun showsAtLeastTheCurrencysDecimals() {
        assertEquals("$227.10", formatUnitPrice(BigDecimal("227.1"), usd, Locale.US))
        assertEquals("$150.00", formatUnitPrice(BigDecimal("150"), usd, Locale.US))
    }
}
