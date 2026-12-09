package com.usesecuro.securoapp

import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.securoapp.ui.PlanPane
import com.usesecuro.securoapp.ui.PlanPane.BUDGETS
import com.usesecuro.securoapp.ui.PlanPane.GOALS
import com.usesecuro.securoapp.ui.PlanPane.INVOICES
import com.usesecuro.securoapp.ui.PlanPane.RECURRING
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanPaneTest {

    @Test
    fun weeklyReviewOrder() {
        // Am I on budget, what is due, how are my goals; then, in business workspaces, the invoices.
        assertEquals(listOf(BUDGETS, RECURRING, GOALS, INVOICES), PlanPane.shown(WorkspaceAccess()::shows))
    }

    @Test
    fun panesFollowTheWorkspaceModules() {
        val access = WorkspaceAccess(modules = setOf("goals", "invoices"))
        assertEquals(listOf(GOALS, INVOICES), PlanPane.shown(access::shows))
    }

    @Test
    fun invoicesShowOnlyWithTheirModule() {
        // Split groups moved to Wealth.
        assertEquals(emptyList<PlanPane>(), PlanPane.shown(WorkspaceAccess(modules = setOf("split_groups"))::shows))
        assertEquals(listOf(INVOICES), PlanPane.shown(WorkspaceAccess(modules = setOf("invoices"))::shows))
        assertEquals(listOf(BUDGETS), PlanPane.shown(WorkspaceAccess(modules = setOf("budgets"))::shows))
    }

    @Test
    fun aPaneTheWorkspaceDropsFallsBackToTheFirstOffered() {
        assertEquals(GOALS, PlanPane.selected(GOALS, listOf(BUDGETS, GOALS)))
        assertEquals(RECURRING, PlanPane.selected(BUDGETS, listOf(RECURRING, GOALS)))
        assertEquals(BUDGETS, PlanPane.selected(GOALS, emptyList()))
    }
}
