package com.usesecuro.core.ui.month

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidingHeaderStateTest {

    private fun header(height: Float) = HidingHeaderState().apply { heightPx = height }

    @Test
    fun readingDownSlidesTheHeaderAwayBeforeTheListMoves() {
        val state = header(height = 120f)

        // The first 120 px of the drag go to the header; the list only gets the rest.
        val taken = state.connection.onPreScroll(Offset(0f, -200f), NestedScrollSource.UserInput)

        assertEquals(-120f, taken.y, 0f)
        assertEquals(-120f, state.offsetPx, 0f)
    }

    @Test
    fun anyScrollBackUpBringsItBackFirst() {
        val state = header(height = 120f)
        state.slideBy(-120f)

        val taken = state.connection.onPreScroll(Offset(0f, 50f), NestedScrollSource.UserInput)

        assertEquals(50f, taken.y, 0f)
        assertEquals(-70f, state.offsetPx, 0f)
    }

    @Test
    fun aShownHeaderLeavesAnUpwardScrollToTheList() {
        val state = header(height = 120f)

        val taken = state.connection.onPreScroll(Offset(0f, 80f), NestedScrollSource.UserInput)

        assertEquals(0f, taken.y, 0f)
        assertEquals(0f, state.offsetPx, 0f)
    }

    @Test
    fun aHeaderTurnedOffStaysPutAndTheListGetsTheWholeScroll() {
        // While selecting or filtering, Transactions keeps its header in place.
        val state = header(height = 120f).apply { enabled = false }

        val taken = state.connection.onPreScroll(Offset(0f, -200f), NestedScrollSource.UserInput)

        assertEquals(0f, taken.y, 0f)
        assertEquals(0f, state.offsetPx, 0f)
    }

    @Test
    fun theMonthPillShowsOnlyOnceMostOfTheHeaderIsGone() {
        val state = header(height = 120f)

        state.slideBy(-50f)
        assertFalse(state.mostlyHidden)

        state.slideBy(-50f)
        assertTrue(state.mostlyHidden)

        // Any scroll back that shows most of the header takes the pill away again.
        state.slideBy(60f)
        assertFalse(state.mostlyHidden)
    }

    @Test
    fun aHeaderThatCantHideNeverShowsThePill() {
        val off = header(height = 120f).apply { enabled = false }
        off.slideBy(-120f)
        assertFalse(off.mostlyHidden)

        // Before it's measured, an empty header isn't "hidden" either.
        assertFalse(header(height = 0f).mostlyHidden)
    }
}
