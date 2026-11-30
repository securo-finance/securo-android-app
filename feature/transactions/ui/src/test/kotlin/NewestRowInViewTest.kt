package com.usesecuro.feature.transactions.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewestRowInViewTest {

    @Test
    fun `a row added above the top of a list at the top scrolls into view`() {
        // The list showed the 28 Nov row first; a transaction saved for 30 Nov now leads it.
        assertTrue(showsNewTop(shownTop = "tx-28-nov", newTop = "local-30-nov", wasAtTop = true))
    }

    @Test
    fun `a list scrolled down keeps its place when a row is added above`() {
        assertFalse(showsNewTop(shownTop = "tx-28-nov", newTop = "local-30-nov", wasAtTop = false))
    }

    @Test
    fun `nothing moves while the top row stays the same`() {
        assertFalse(showsNewTop(shownTop = "tx-28-nov", newTop = "tx-28-nov", wasAtTop = true))
    }

    @Test
    fun `an emptied list does not scroll`() {
        assertFalse(showsNewTop(shownTop = "tx-28-nov", newTop = null, wasAtTop = true))
    }
}
