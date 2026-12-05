package com.usesecuro.feature.dashboard.ui

import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.ATTENTION
import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.BUDGETS
import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.CATEGORIES
import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.RECENT
import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.SHORTCUTS
import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.SUMMARY
import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.TREND
import com.usesecuro.feature.dashboard.ui.DashBoardItemsKeys.UPCOMING
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {

    @Test
    fun `without a saved arrangement Home keeps Securo's default order`() {
        assertEquals(
            listOf(SUMMARY, SHORTCUTS, ATTENTION, CATEGORIES, BUDGETS, TREND, RECENT, UPCOMING),
            homeCardOrder(null),
        )
    }

    @Test
    fun `the web's order is followed and what it hides stays hidden`() {
        val order = homeCardOrder(listOf("transactions", "overview", "spending-by-category"))

        assertEquals(listOf(RECENT, SUMMARY, SHORTCUTS, CATEGORIES, BUDGETS), order)
    }

    @Test
    fun `widgets the phone can't draw are skipped`() {
        val order = homeCardOrder(listOf("goals", "plugin:acme/sales:mrr", "overview", "credit-cards"))

        assertEquals(listOf(SUMMARY, SHORTCUTS, BUDGETS), order)
    }

    @Test
    fun `without the summary the shortcuts lead, and budgets close without spending`() {
        assertEquals(listOf(SHORTCUTS, TREND, BUDGETS), homeCardOrder(listOf("balance-flow")))
    }

    @Test
    fun `what needs attention takes the first of uncategorized and flagged, once`() {
        val order = homeCardOrder(listOf("overview", "flagged", "balance-flow", "uncategorized"))

        assertEquals(listOf(SUMMARY, SHORTCUTS, ATTENTION, TREND, BUDGETS), order)
    }

    @Test
    fun `an empty arrangement leaves only the phone's own cards`() {
        assertEquals(listOf(SHORTCUTS, BUDGETS), homeCardOrder(emptyList()))
    }
}
