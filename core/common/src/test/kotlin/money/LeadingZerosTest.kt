package com.usesecuro.core.common.money

import org.junit.Assert.assertEquals
import org.junit.Test

class LeadingZerosTest {
    @Test
    fun zerosBeforeADigitDrop() {
        assertEquals("7", withoutLeadingZeros("007"))
        assertEquals("12,5", withoutLeadingZeros("0012,5"))
        assertEquals("-5", withoutLeadingZeros("-05"))
        assertEquals("100", withoutLeadingZeros("100"))
    }

    @Test
    fun aLoneZeroAndTheZeroBeforeASeparatorStay() {
        assertEquals("0", withoutLeadingZeros("0"))
        assertEquals("0", withoutLeadingZeros("000"))
        assertEquals("0,50", withoutLeadingZeros("0,50"))
        assertEquals("0.5", withoutLeadingZeros("00.5"))
        assertEquals("-0,5", withoutLeadingZeros("-0,5"))
    }

    @Test
    fun aSeparatorTypedFirstGetsItsZero() {
        assertEquals("0,", withoutLeadingZeros(","))
        assertEquals("0.", withoutLeadingZeros("."))
        assertEquals("-0,", withoutLeadingZeros("-,"))
        assertEquals("", withoutLeadingZeros(""))
        assertEquals("-", withoutLeadingZeros("-"))
    }

    @Test
    fun theDecimalsAreLeftAlone() {
        assertEquals("1,005", withoutLeadingZeros("01,005"))
        assertEquals("1.000,00", withoutLeadingZeros("01.000,00"))
    }
}
