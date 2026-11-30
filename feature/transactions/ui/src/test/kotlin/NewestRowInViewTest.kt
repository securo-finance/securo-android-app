package com.usesecuro.feature.transactions.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewestRowInViewTest {

    @Test
    fun aRowAddedAboveTheTopOfAListAtTheTopScrollsIntoView() {
        // The list showed the 28 Nov row first; a transaction saved for 30 Nov now leads it.
        assertTrue(showsNewTop(shownTop = "tx-28-nov", newTop = "local-30-nov", wasAtTop = true))
    }

    @Test
    fun aListScrolledDownKeepsItsPlaceWhenARowIsAddedAbove() {
        assertFalse(showsNewTop(shownTop = "tx-28-nov", newTop = "local-30-nov", wasAtTop = false))
    }

    @Test
    fun nothingMovesWhileTheTopRowStaysTheSame() {
        assertFalse(showsNewTop(shownTop = "tx-28-nov", newTop = "tx-28-nov", wasAtTop = true))
    }

    @Test
    fun anEmptiedListDoesNotScroll() {
        assertFalse(showsNewTop(shownTop = "tx-28-nov", newTop = null, wasAtTop = true))
    }
}
