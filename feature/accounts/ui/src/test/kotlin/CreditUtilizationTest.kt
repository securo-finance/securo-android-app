package com.usesecuro.feature.accounts.ui

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.accounts.ui.detail.UtilizationBand
import com.usesecuro.feature.accounts.ui.detail.utilizationBand
import com.usesecuro.feature.accounts.ui.detail.utilizationOf
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CreditUtilizationTest {

    @Test
    fun bandsFollowTheWebThresholds() {
        assertEquals(UtilizationBand.LOW, utilizationBand(0f))
        assertEquals(UtilizationBand.LOW, utilizationBand(0.29f))
        assertEquals(UtilizationBand.MODERATE, utilizationBand(0.3f))
        assertEquals(UtilizationBand.MODERATE, utilizationBand(0.69f))
        assertEquals(UtilizationBand.HIGH, utilizationBand(0.7f))
        assertEquals(UtilizationBand.HIGH, utilizationBand(0.89f))
        assertEquals(UtilizationBand.CRITICAL, utilizationBand(0.9f))
        assertEquals(UtilizationBand.CRITICAL, utilizationBand(1.2f))
    }

    @Test
    fun utilizationIsTheShareOfTheLimitInUse() {
        assertEquals(0.73612f, utilizationOf(usd("2500.00"), usd("659.70"))!!, 0.0001f)
        // Over the limit stays over 1, so the label can say so; the bar clamps on its own.
        assertEquals(1.1f, utilizationOf(usd("1000.00"), usd("-100.00"))!!, 0.0001f)
        // More available than the limit (a credit balance) is no use, not a negative share.
        assertEquals(0f, utilizationOf(usd("1000.00"), usd("1200.00"))!!, 0f)
    }

    @Test
    fun noBarWithoutAPositiveLimitAndAvailableCredit() {
        assertNull(utilizationOf(null, usd("10.00")))
        assertNull(utilizationOf(usd("1000.00"), null))
        assertNull(utilizationOf(usd("0.00"), usd("0.00")))
    }

    private fun usd(amount: String) = Money(BigDecimal(amount), CurrencyCode("USD"))
}
