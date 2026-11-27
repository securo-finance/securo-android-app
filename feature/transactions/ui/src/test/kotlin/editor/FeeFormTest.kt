package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class FeeFormTest {

    private val form = TransactionForm(date = LocalDate(2026, 9, 29), amount = "500", addFee = true)

    @Test
    fun percentagesRunFromOneToFiftyInGroupsOfTen() {
        val groups = percentGroups()
        assertEquals(listOf(1..10, 11..20, 21..30, 31..40, 41..50), groups)
    }

    @Test
    fun theFormDescribesItsFee() {
        assertEquals(BigDecimal("50.00"), form.copy(feePercent = 10).feeSpec()!!.amountFor(BigDecimal("500")))
        assertEquals(BigDecimal("12.00"), form.copy(feeMode = FeeMode.FIXED, feeFixed = "12").feeSpec()!!.amountFor(BigDecimal("500")))
        // A fixed fee needs a positive amount; percentages outside 1–50 are pulled back in.
        assertNull(form.copy(feeMode = FeeMode.FIXED, feeFixed = "0").feeSpec())
        assertEquals(BigDecimal(50), form.copy(feePercent = 80).feeSpec()!!.value)
    }

    @Test
    fun bothAddsTheFixedAmountToThePercentage() {
        // (500 × 10%) + 5 = 55.
        val both = form.copy(feeMode = FeeMode.BOTH, feePercent = 10, feeFixed = "5")
        assertEquals(BigDecimal("55.00"), both.feeSpec()!!.amountFor(BigDecimal("500")))
        // With the smaller factor: (500 × 1.0%) + 5 = 10.
        assertEquals(BigDecimal("10.00"), both.copy(feeFine = true).feeSpec()!!.amountFor(BigDecimal("500")))
        // The fixed part is required.
        assertNull(both.copy(feeFixed = "").feeSpec())
    }

    @Test
    fun theSmallerFactorMakesEveryChoiceTenTimesSmaller() {
        // 5 is 5% (× 0.05), or 0.5% (× 0.005) with the smaller factor.
        assertEquals(BigDecimal("25.00"), form.copy(feePercent = 5).feeSpec()!!.amountFor(BigDecimal("500")))
        assertEquals(BigDecimal("2.50"), form.copy(feePercent = 5, feeFine = true).feeSpec()!!.amountFor(BigDecimal("500")))
        assertEquals("0.5%", percentLabel(5, fine = true))
        assertEquals("5.0%", percentLabel(50, fine = true))
        assertEquals("1.0%", percentLabel(10, fine = true))
        assertEquals("50%", percentLabel(50, fine = false))
    }
}
