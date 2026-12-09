package com.usesecuro.core.ui.form

import com.usesecuro.core.designsystem.theme.ConfirmMotion
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmationHoldTest {

    @Test
    fun normalSpeedHoldsForTheConfirmation() {
        assertEquals(ConfirmMotion.HOLD_MILLIS, confirmationHoldMillis(1f))
    }

    @Test
    fun removedAnimationsCloseAtOnce() {
        assertEquals(0L, confirmationHoldMillis(0f))
    }

    @Test
    fun slowedAnimationsStretchTheHoldUpToACap() {
        assertEquals(ConfirmMotion.HOLD_MILLIS * 2, confirmationHoldMillis(2f))
        assertEquals(ConfirmMotion.HOLD_MILLIS * 10, confirmationHoldMillis(20f))
    }
}
