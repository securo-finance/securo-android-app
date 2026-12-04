package com.usesecuro.core.designsystem.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The FAB steps aside while the content scrolls down and returns when it scrolls up. */
class FabScrollVisibilityTest {

    private val fab = FabScrollVisibility()

    private fun drag(y: Float) = fab.connection.onPreScroll(Offset(0f, y), NestedScrollSource.UserInput)

    @Test
    fun startsShown() = assertTrue(fab.visible)

    @Test
    fun hidesWhileReadingOnAndReturnsOnScrollUp() {
        drag(-12f)
        assertFalse(fab.visible)
        drag(-40f)
        assertFalse(fab.visible)

        drag(5f)
        assertTrue(fab.visible)
    }

    @Test
    fun sidewaysSwipesLeaveItAlone() {
        // Months and tabs page sideways; that isn't reading on.
        fab.connection.onPreScroll(Offset(-80f, 0f), NestedScrollSource.UserInput)
        assertTrue(fab.visible)
    }

    @Test
    fun consumesNothing() {
        // The lists still get the whole scroll.
        assertEquals(Offset.Zero, drag(-12f))
    }
}
