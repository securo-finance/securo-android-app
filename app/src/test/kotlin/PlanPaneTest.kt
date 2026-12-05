package com.usesecuro.securoapp

import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.securoapp.ui.PlanPane
import com.usesecuro.securoapp.ui.PlanPane.BUDGETS
import com.usesecuro.securoapp.ui.PlanPane.GOALS
import com.usesecuro.securoapp.ui.PlanPane.MORE
import com.usesecuro.securoapp.ui.PlanPane.RECURRING
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanPaneTest {

    @Test
    fun weeklyReviewOrder() {
        // Am I on budget, what is due, how are my goals; then what is used now and then.
        assertEquals(listOf(BUDGETS, RECURRING, GOALS, MORE), PlanPane.shown(WorkspaceAccess()::shows))
    }

    @Test
    fun panesFollowTheWorkspaceModules() {
        val access = WorkspaceAccess(modules = setOf("goals", "invoices"))
        assertEquals(listOf(GOALS, MORE), PlanPane.shown(access::shows))
    }

    @Test
    fun moreShowsOnlyWithInvoices() {
        // Split groups moved to Wealth.
        assertEquals(emptyList<PlanPane>(), PlanPane.shown(WorkspaceAccess(modules = setOf("split_groups"))::shows))
        assertEquals(listOf(MORE), PlanPane.shown(WorkspaceAccess(modules = setOf("invoices"))::shows))
        assertEquals(listOf(BUDGETS), PlanPane.shown(WorkspaceAccess(modules = setOf("budgets"))::shows))
    }

    @Test
    fun aPaneTheWorkspaceDropsFallsBackToTheFirstOffered() {
        assertEquals(GOALS, PlanPane.selected(GOALS, listOf(BUDGETS, GOALS)))
        assertEquals(RECURRING, PlanPane.selected(BUDGETS, listOf(RECURRING, GOALS)))
        assertEquals(BUDGETS, PlanPane.selected(GOALS, emptyList()))
    }
}
