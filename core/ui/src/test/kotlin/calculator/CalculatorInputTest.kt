package com.usesecuro.core.ui.calculator

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorInputTest {

    private fun type(keys: String): CalculatorInput = keys.fold(CalculatorInput()) { input, key ->
        when (key) {
            in '0'..'9' -> input.digit(key)
            '.' -> input.dot()
            '%' -> input.percent()
            '<' -> input.backspace()
            'C' -> input.clear()
            else -> input.operator(key)
        }
    }

    private fun result(keys: String) = type(keys).result?.toPlainString()

    @Test
    fun theFourOperationsWithPrecedence() {
        assertEquals("5.00", result("2+3"))
        assertEquals("-1.00", result("2−3"))
        assertEquals("14.00", result("2+3×4"))
        assertEquals("1.50", result("3÷2"))
        assertEquals("3.33", result("10÷3"))
    }

    @Test
    fun percentIsAShareAfterPlusOrMinusAndAFractionOtherwise() {
        assertEquals("220.00", result("200+10%"))
        assertEquals("180.00", result("200−10%"))
        assertEquals("5.00", result("50×10%"))
        assertEquals("0.10", result("10%"))
    }

    @Test
    fun aTrailingOperatorIsIgnored() {
        assertEquals("12.00", result("12+"))
        assertFalse(type("12").hasOperation)
        assertTrue(type("12+1").hasOperation)
    }

    @Test
    fun divisionByZeroHasNoResult() {
        val input = type("5÷0")
        assertNull(input.result)
        assertTrue(input.dividesByZero)
    }

    @Test
    fun typingRules() {
        // A new operator replaces the last one; only minus can start.
        assertEquals("2×", type("2+×").text)
        assertEquals("", type("+").text)
        assertEquals("−5", type("−5").text)
        // One dot per number, and a leading dot gets its zero.
        assertEquals("0.5", type(".5.").text)
        assertEquals("1.5+0.2", type("1.5+.2").text)
        // No leading zeros, and nothing after a percent.
        assertEquals("7", type("07").text)
        assertEquals("10%", type("10%5").text)
        assertEquals("1", type("12<").text)
        assertEquals("", type("12C").text)
    }

    @Test
    fun startsFromTheFieldAndFillsItBack() {
        assertEquals("230", CalculatorInput.from(BigDecimal("230.00")).text)
        assertEquals("", CalculatorInput.from(null).text)
        assertEquals("230.5", BigDecimal("230.50").toFieldText())
        assertEquals("0.33", BigDecimal("0.333").toFieldText())
    }

    @Test
    fun aResultTooLargeForAnAmountIsAnErrorNotAFieldValue() {
        // 13 whole digits is the most an amount holds: still handed over.
        val largest = type("9999999999999")
        assertFalse(largest.tooLarge)
        assertEquals("9999999999999.00", largest.usableResult?.toPlainString())

        // Times 10 is 14 digits: the form would refuse it ("Enter an amount greater than zero").
        val overflow = type("9999999999999×10")
        assertTrue(overflow.tooLarge)
        assertNull(overflow.usableResult)
        assertTrue(type("−9999999999999×10").tooLarge)
    }

    @Test
    fun aNumberStopsAtAnAmountsDigits() {
        assertEquals("999999999999999", type("9999999999999999").text)
    }
}
