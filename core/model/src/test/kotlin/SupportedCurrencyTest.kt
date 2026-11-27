package com.usesecuro.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportedCurrencyTest {
    private val real = SupportedCurrency("BRL", "R$", "Real Brasileiro", "")

    @Test
    fun matchesCodeNameOrSymbolIgnoringCase() {
        assertTrue(real.matches("brl"))
        assertTrue(real.matches("brasil"))
        assertTrue(real.matches("R$"))
        assertTrue(real.matches("  "))
        assertFalse(real.matches("euro"))
    }

    @Test
    fun defaultsMatchSecuroServerList() {
        assertEquals(52, SupportedCurrency.Defaults.size)
        assertEquals(
            SupportedCurrency.Defaults.size,
            SupportedCurrency.Defaults.map { it.code }.toSet().size
        )
    }
}
