package com.usesecuro.feature.dashboard.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutsInViewTest {

    @Test
    fun `no row on screen leaves the add button shown`() {
        assertFalse(ShortcutsInView().any)
    }

    @Test
    fun `a row on screen hides the add button until it leaves`() {
        val tracker = ShortcutsInView()
        val row = Any()

        tracker.report(row, visible = true)
        assertTrue(tracker.any)

        tracker.report(row, visible = false)
        assertFalse(tracker.any)
    }

    @Test
    fun `while months swipe, the incoming row still counts after the outgoing one leaves`() {
        val tracker = ShortcutsInView()
        val outgoing = Any()
        val incoming = Any()
        tracker.report(outgoing, visible = true)

        // The next month's row comes in before the current one reports it has gone.
        tracker.report(incoming, visible = true)
        tracker.report(outgoing, visible = false)

        assertTrue(tracker.any)
    }
}
