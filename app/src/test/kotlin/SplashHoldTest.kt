package com.usesecuro.securoapp

import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashHoldTest {
    private var time = 1_000L
    private val hold = SplashHold(maxHold = 2.seconds, now = { time })

    @Test
    fun holdsUntilTheFirstScreenIsReady() {
        assertFalse(hold.canDraw())
        time += 500
        assertFalse(hold.canDraw())
        hold.release()
        assertTrue(hold.canDraw())
    }

    @Test
    fun neverHoldsLongerThanItsLimit() {
        time += 1_999
        assertFalse(hold.canDraw())
        time += 1
        assertTrue(hold.canDraw())
    }
}
