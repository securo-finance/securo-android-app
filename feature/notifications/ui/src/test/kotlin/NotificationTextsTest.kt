package com.usesecuro.feature.notifications.ui

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.notifications.repositoryapi.NotificationDetails
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class NotificationTextsTest {

    private val usd = CurrencyCode("USD")

    private fun budget(spent: String, limit: String, threshold: Int = 80) =
        NotificationDetails.BudgetThreshold("Donations", threshold, Money(BigDecimal(spent), usd), Money(BigDecimal(limit), usd))

    @Test
    fun saysHowMuchIsSpentNotWhichThresholdWasCrossed() {
        assertEquals(85, budget("170.00", "200.00").spentPercent())
        // Rounded down, like the web app: 89.99% is 89%.
        assertEquals(89, budget("89.99", "100.00").spentPercent())
        assertEquals(105, budget("105.00", "100.00", threshold = 100).spentPercent())
    }

    @Test
    fun aZeroLimitFallsBackToTheThreshold() {
        assertEquals(80, budget("10.00", "0.00").spentPercent())
    }
}
