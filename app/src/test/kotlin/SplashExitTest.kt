package com.usesecuro.securoapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashExitTest {
    @Test
    fun `the exit animates only when the system allows animations`() {
        assertTrue(SplashExit.animated(animatorsEnabled = true))
        assertFalse(SplashExit.animated(animatorsEnabled = false))
    }

    @Test
    fun `the exit stays within a standard screen change`() {
        assertTrue(SplashExit.TOTAL_MILLIS <= STANDARD_SCREEN_CHANGE_MILLIS)
        assertEquals(SplashExit.FADE_DELAY_MILLIS + SplashExit.FADE_MILLIS, SplashExit.TOTAL_MILLIS)
    }

    @Test
    fun `the mark grows a little, never past a tenth`() {
        assertTrue(SplashExit.ICON_END_SCALE > 1f && SplashExit.ICON_END_SCALE <= MAX_SCALE)
    }

    private companion object {
        const val STANDARD_SCREEN_CHANGE_MILLIS = 400L
        const val MAX_SCALE = 1.1f
    }
}
