package com.usesecuro.securoapp

import com.usesecuro.feature.accounts.navigation.AccountEditorKey
import com.usesecuro.feature.accounts.navigation.AccountsKey
import com.usesecuro.feature.auth.navigation.AuthKey
import com.usesecuro.feature.budgets.navigation.BudgetEditorKey
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import com.usesecuro.feature.categories.navigation.CategoriesKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.onboarding.navigation.OnboardingKey
import com.usesecuro.feature.recurring.navigation.RecurringKey
import com.usesecuro.feature.reports.navigation.ReportsKey
import com.usesecuro.securoapp.navigation.PlanKey
import com.usesecuro.securoapp.navigation.TopLevelDestination
import com.usesecuro.securoapp.navigation.TopLevelDestination.HOME
import com.usesecuro.securoapp.navigation.TopLevelDestination.PLAN
import com.usesecuro.securoapp.navigation.TopLevelDestination.TRANSACTIONS
import com.usesecuro.securoapp.navigation.TopLevelDestination.WEALTH
import com.usesecuro.securoapp.navigation.TransactionsSectionKey
import com.usesecuro.securoapp.navigation.WealthKey
import com.usesecuro.core.ui.workspace.WorkspaceAccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelDestinationTest {

    @Test
    fun fourTaskNamedSections() {
        assertEquals(listOf("HOME", "TRANSACTIONS", "PLAN", "WEALTH"), TopLevelDestination.entries.map { it.name })
        assertEquals(DashboardKey, HOME.key)
        assertEquals(TransactionsSectionKey, TRANSACTIONS.key)
        assertEquals(PlanKey, PLAN.key)
        assertEquals(WealthKey, WEALTH.key)
    }

    @Test
    fun weeklyPlanningAndWealthModulesLiveInTheirSections() {
        assertTrue(BudgetsKey in PLAN.sectionKeys)
        assertTrue(RecurringKey in PLAN.sectionKeys)
        // A split group's first question is a balance (who owes whom), next to the accounts.
        assertTrue(GroupsKey in WEALTH.sectionKeys)
        assertFalse(GroupsKey in PLAN.sectionKeys)
        assertTrue(AccountsKey in WEALTH.sectionKeys)
        assertTrue(ReportsKey in WEALTH.sectionKeys)
        // Rare configuration sits behind the profile avatar, not in a section.
        assertTrue(TopLevelDestination.entries.none { CategoriesKey in it.sectionKeys })
    }

    @Test
    fun barShowsOnlyOnTheMainScreens() {
        assertTrue(TRANSACTIONS.showsBarOver(TransactionsSectionKey))
        assertTrue(PLAN.showsBarOver(PlanKey))
        // Modules opened from a hub hide it, though they stay part of their section.
        assertFalse(PLAN.showsBarOver(BudgetsKey))
        assertFalse(WEALTH.showsBarOver(ReportsKey))
    }

    @Test
    fun formsAreFullScreen() {
        assertFalse(PLAN.showsBarOver(BudgetEditorKey(month = "2026-09-01")))
        assertFalse(WEALTH.showsBarOver(AccountEditorKey()))
        assertFalse(TRANSACTIONS.showsBarOver(null))
    }

    @Test
    fun budgetAlertsStillOpenBudgets() {
        assertEquals(PLAN to null, TopLevelDestination.forRequest("BUDGETS"))
        assertEquals(WEALTH to null, TopLevelDestination.forRequest("WEALTH"))
        assertNull(TopLevelDestination.forRequest("SETUP"))
        assertNull(TopLevelDestination.forRequest(null))
    }

    @Test
    fun onlyHomeStartsTheMainApp() {
        assertTrue(TopLevelDestination.isMainStart(DashboardKey))
        assertFalse(TopLevelDestination.isMainStart(AuthKey))
        assertFalse(TopLevelDestination.isMainStart(OnboardingKey))
    }

    @Test
    fun everySectionKeyCanBeSaved() {
        // Navigation 3 saves back stacks by serializing keys; a missing serializer crashes at runtime.
        TopLevelDestination.entries.forEach { destination ->
            val key = destination.key
            val serializer = serializer(key::class.java)
            assertEquals(key, Json.decodeFromString(serializer, Json.encodeToString(serializer, key)))
        }
    }

    @Test
    fun sectionsFollowTheWorkspaceModules() {
        val access = WorkspaceAccess(modules = setOf("transactions", "reports"))
        assertTrue(HOME.isShown(access::shows))
        assertTrue(TRANSACTIONS.isShown(access::shows))
        assertFalse(PLAN.isShown(access::shows))
        assertTrue(WEALTH.isShown(access::shows))
    }

    @Test
    fun splitGroupsAloneShowWealthNotPlan() {
        val access = WorkspaceAccess(modules = setOf("split_groups"))
        assertFalse(PLAN.isShown(access::shows))
        assertTrue(WEALTH.isShown(access::shows))
    }

    @Test
    fun unknownModulesShowEverySection() {
        val access = WorkspaceAccess()
        assertTrue(TopLevelDestination.entries.all { it.isShown(access::shows) })
    }

    @Test
    fun aBudgetAlertOpensPlansBudgetsTabNotASecondBudgetsScreen() {
        assertEquals(com.usesecuro.securoapp.ui.PlanPane.BUDGETS, TopLevelDestination.planPaneFor("BUDGETS"))
        assertNull(TopLevelDestination.planPaneFor("PLAN"))
        assertNull(TopLevelDestination.planPaneFor(null))
    }
}
