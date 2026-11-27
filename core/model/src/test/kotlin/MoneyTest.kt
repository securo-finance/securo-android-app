package com.usesecuro.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test
    fun addsAmountsInSameCurrency() {
        assertEquals(Money.of("12.60", "USD"), Money.of("10.25", "USD") + Money.of("2.35", "USD"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMixedCurrencies() {
        Money.of("1.00", "USD") + Money.of("1.00", "EUR")
    }

    @Test(expected = ArithmeticException::class)
    fun rejectsMoreThanTwoDecimals() {
        Money.of("1.005", "USD")
    }
}
