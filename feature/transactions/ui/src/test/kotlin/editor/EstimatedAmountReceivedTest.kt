package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The amount received a cross-currency transfer suggests, from the accounts' implied rates. */
class EstimatedAmountReceivedTest {

    private val pesos =
        AccountOption("dop", "Cash", "DOP", Money(BigDecimal("7700.00"), CurrencyCode("DOP")))
    private val dollars = AccountOption(
        "usd",
        "Savings",
        "USD",
        Money(BigDecimal("100.00"), CurrencyCode("USD")),
        balanceInPrimary = Money(BigDecimal("6000.00"), CurrencyCode("DOP")),
    )

    @Test
    fun primaryToForeignDividesByTheForeignRate() {
        assertEquals(
            BigDecimal("16.67"),
            estimatedAmountReceived(BigDecimal("1000"), pesos, dollars, "DOP")
        )
    }

    @Test
    fun foreignToPrimaryMultipliesByItsRate() {
        assertEquals(
            BigDecimal("600.00"),
            estimatedAmountReceived(BigDecimal("10"), dollars, pesos, "DOP")
        )
    }

    @Test
    fun unknownRateSuggestsNothing() {
        val empty = dollars.copy(balance = Money(BigDecimal.ZERO, CurrencyCode("USD")))
        assertNull(estimatedAmountReceived(BigDecimal("1000"), pesos, empty, "DOP"))
        assertNull(
            estimatedAmountReceived(
                BigDecimal("1000"),
                pesos,
                dollars.copy(balanceInPrimary = null),
                "DOP"
            )
        )
    }
}
