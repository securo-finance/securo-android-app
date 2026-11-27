package com.usesecuro.core.common.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AmountParsingTest {
    @Test
    fun aSingleSeparatorIsTheDecimalPoint() {
        assertEquals(BigDecimal("1.24"), parseAmount("1.24"))
        assertEquals(BigDecimal("1.24"), parseAmount("1,24"))
        // Three decimals: refused, never a thousand times the amount.
        assertNull(parseAmount("1.239"))
        assertNull(parseAmount("1,239"))
    }

    @Test
    fun bothSeparatorsOrRepeatedOnesGroup() {
        assertEquals(BigDecimal("1234.56"), parseAmount("1,234.56"))
        assertEquals(BigDecimal("1234.56"), parseAmount("1.234,56"))
        assertEquals(BigDecimal("1234567.00"), parseAmount("1.234.567"))
    }

    @Test
    fun tooManyWholeDigitsAreRefused() {
        assertEquals(BigDecimal("9999999999999.00"), parseAmount("9999999999999"))
        assertNull(parseAmount("99999999999999"))
        assertNull(parseAmount("99999999999999999"))
    }

    @Test
    fun amountFieldsRefuseWhatCantBecomeAnAmount() {
        assertTrue(fitsAmountInput("1.23"))
        assertTrue(fitsAmountInput("1,"))
        assertTrue(fitsAmountInput("-5"))
        assertFalse(fitsAmountInput("1.239"))
        assertTrue(fitsAmountInput("9999999999999"))
        assertFalse(fitsAmountInput("99999999999999"))
    }
}
