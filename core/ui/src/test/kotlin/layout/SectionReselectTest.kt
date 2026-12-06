package com.usesecuro.core.ui.layout

import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SectionReselectTest {

    @Test
    fun eachTapAfterCollectingScrollsOnce() = runTest(UnconfinedTestDispatcher()) {
        val reselections = SectionReselections()
        // A tap before the list was on screen (another pane at the time) is not replayed.
        reselections.reselect()
        Snapshot.sendApplyNotifications()
        var scrolls = 0
        val job = launch { reselections.taps().collect { scrolls++ } }
        runCurrent()
        assertEquals(0, scrolls)

        reselections.reselect()
        Snapshot.sendApplyNotifications()
        runCurrent()
        assertEquals(1, scrolls)

        reselections.reselect()
        Snapshot.sendApplyNotifications()
        runCurrent()
        assertEquals(2, scrolls)
        job.cancel()
    }
}
