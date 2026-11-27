@file:OptIn(ExperimentalCoroutinesApi::class)

package com.usesecuro.core.designsystem.component

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentLoadingVisibilityTest {

    private val delay = 500.milliseconds
    private val show = 500.milliseconds

    /** Mirrors the LaunchedEffect: a new [isLoading] cancels the previous run. */
    private class Driver(private val scope: CoroutineScope, val visibility: ContentLoadingVisibility) {
        private var job: Job? = null

        fun set(isLoading: Boolean) {
            job?.cancel()
            job = scope.launch { visibility.follow(isLoading, 500.milliseconds, 500.milliseconds) }
        }
    }

    private fun TestScope.driver() = Driver(backgroundScope, ContentLoadingVisibility(timeSource = testScheduler.timeSource))

    @Test
    fun fastWorkNeverShowsTheIndicator() = runTest {
        val driver = driver()
        driver.set(true)
        advanceTimeBy(delay - 1.milliseconds)
        driver.set(false)
        advanceUntilIdle()

        assertFalse(driver.visibility.isVisible)
    }

    @Test
    fun slowWorkShowsTheIndicatorAfterTheDelay() = runTest {
        val driver = driver()
        driver.set(true)
        advanceTimeBy(delay - 1.milliseconds)
        assertFalse(driver.visibility.isVisible)

        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertTrue(driver.visibility.isVisible)
    }

    @Test
    fun onceShownItStaysForTheMinimumTime() = runTest {
        val driver = driver()
        driver.set(true)
        advanceTimeBy(delay)
        runCurrent()
        advanceTimeBy(100.milliseconds)
        driver.set(false)

        // Counted from when it appeared: 100 ms already passed, 400 ms remain.
        advanceTimeBy(show - 100.milliseconds - 1.milliseconds)
        assertTrue(driver.visibility.isVisible)
        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertFalse(driver.visibility.isVisible)
    }

    @Test
    fun hidesAtOnceWhenShownLongEnough() = runTest {
        val driver = driver()
        driver.set(true)
        advanceTimeBy(delay + show)
        driver.set(false)
        runCurrent()

        assertFalse(driver.visibility.isVisible)
    }

    @Test
    fun loadingAgainWhileHidingKeepsItUp() = runTest {
        val driver = driver()
        driver.set(true)
        advanceTimeBy(delay)
        runCurrent()
        driver.set(false)
        advanceTimeBy(100.milliseconds)
        driver.set(true)
        advanceUntilIdle()

        assertTrue(driver.visibility.isVisible)
    }
}
