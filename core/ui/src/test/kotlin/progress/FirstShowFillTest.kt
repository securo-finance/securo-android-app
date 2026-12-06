package com.usesecuro.core.ui.progress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstShowFillTest {

    @Test
    fun aBarShowingForTheFirstTimeStartsEmpty() {
        assertEquals(0f, fillStart(target = 0.41f, alreadyFilled = false, still = false))
    }

    @Test
    fun aBarThatAlreadyFilledStartsAtItsValue() {
        assertEquals(0.41f, fillStart(target = 0.41f, alreadyFilled = true, still = false))
    }

    @Test
    fun previewsAndScreenshotsDrawTheValue() {
        assertEquals(0.41f, fillStart(target = 0.41f, alreadyFilled = false, still = true))
    }

    @Test
    fun theFirstFillIsTheSlowEntrance() {
        assertEquals(FILL_MILLIS, fillMillis(alreadyFilled = false))
    }

    @Test
    fun aChangeToAFilledBarIsShorterThanTheEntrance() {
        assertEquals(REFILL_MILLIS, fillMillis(alreadyFilled = true))
        assertTrue(fillMillis(alreadyFilled = true) < fillMillis(alreadyFilled = false))
    }
}
