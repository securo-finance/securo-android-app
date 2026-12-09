package com.usesecuro.core.designsystem.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class StepMotionTest {

    @Test
    fun aLaterMonthComesFromTheRightInLeftToRight() {
        assertEquals(1, StepMotion.enterSide(forward = true, rtl = false))
        assertEquals(-1, StepMotion.enterSide(forward = false, rtl = false))
    }

    @Test
    fun rightToLeftLayoutsMirrorTheStep() {
        assertEquals(-1, StepMotion.enterSide(forward = true, rtl = true))
        assertEquals(1, StepMotion.enterSide(forward = false, rtl = true))
    }
}
