package com.usesecuro.securoapp

import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceModules
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKind
import com.usesecuro.feature.transactions.navigation.TransactionSearchKey
import com.usesecuro.securoapp.LauncherShortcut.EXPENSE
import com.usesecuro.securoapp.LauncherShortcut.INCOME
import com.usesecuro.securoapp.LauncherShortcut.SEARCH
import com.usesecuro.securoapp.LauncherShortcut.TRANSFER
import com.usesecuro.securoapp.navigation.TopLevelDestination
import com.usesecuro.securoapp.navigation.TopLevelDestination.HOME
import com.usesecuro.securoapp.navigation.openRequested
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherShortcutTest {

    @Test
    fun theSameFourAsHomesRowInItsOrder() {
        assertEquals(listOf(EXPENSE, INCOME, TRANSFER, SEARCH), LauncherShortcut.offeredFor(WorkspaceAccess()))
    }

    @Test
    fun viewOnlyWorkspaceOffersOnlySearch() {
        assertEquals(listOf(SEARCH), LauncherShortcut.offeredFor(WorkspaceAccess(canWrite = false)))
    }

    @Test
    fun noneSignedOutOrWithoutTransactions() {
        assertTrue(LauncherShortcut.offeredFor(null).isEmpty())
        val noTransactions = WorkspaceAccess(modules = setOf(WorkspaceModules.BUDGETS))
        assertTrue(LauncherShortcut.offeredFor(noTransactions).isEmpty())
    }

    @Test
    fun eachOpensItsScreenOverHome() {
        assertEquals(
            HOME to TransactionEditorKey(kind = TransactionEditorKind.EXPENSE),
            TopLevelDestination.forRequest(EXPENSE.request),
        )
        assertEquals(
            HOME to TransactionEditorKey(kind = TransactionEditorKind.INCOME),
            TopLevelDestination.forRequest(INCOME.request),
        )
        assertEquals(
            HOME to TransactionEditorKey(kind = TransactionEditorKind.TRANSFER),
            TopLevelDestination.forRequest(TRANSFER.request),
        )
        assertEquals(HOME to TransactionSearchKey, TopLevelDestination.forRequest(SEARCH.request))
    }

    @Test
    fun aShortcutTheWorkspaceDoesntAllowOpensJustHome() {
        // The Quick Settings tile is always there; in a view-only workspace it can't open the form.
        val viewOnly = WorkspaceAccess(canWrite = false)
        val allow = { shortcut: LauncherShortcut -> shortcut in LauncherShortcut.offeredFor(viewOnly) }
        assertEquals(HOME to null, TopLevelDestination.forRequest(EXPENSE.request, allow))
        assertEquals(HOME to TransactionSearchKey, TopLevelDestination.forRequest(SEARCH.request, allow))
    }

    @Test
    fun homesRowCountsAsUsingTheShortcut() {
        assertEquals(EXPENSE, TopLevelDestination.shortcutFor(TransactionEditorKey(kind = TransactionEditorKind.EXPENSE)))
        assertEquals(INCOME, TopLevelDestination.shortcutFor(TransactionEditorKey(kind = TransactionEditorKind.INCOME)))
        assertEquals(TRANSFER, TopLevelDestination.shortcutFor(TransactionEditorKey(kind = TransactionEditorKind.TRANSFER)))
        assertEquals(SEARCH, TopLevelDestination.shortcutFor(TransactionSearchKey))
    }

    @Test
    fun otherScreensAreNoShortcut() {
        // The add button (no kind), an existing transaction, a copy or a form started from an account.
        assertNull(TopLevelDestination.shortcutFor(TransactionEditorKey()))
        assertNull(TopLevelDestination.shortcutFor(TransactionEditorKey(transactionId = "t1")))
        assertNull(TopLevelDestination.shortcutFor(TransactionEditorKey(duplicateOf = "t1", kind = TransactionEditorKind.EXPENSE)))
        assertNull(TopLevelDestination.shortcutFor(TransactionEditorKey(accountId = "a1", kind = TransactionEditorKind.EXPENSE)))
        assertNull(TopLevelDestination.shortcutFor(HOME.key))
    }

    @Test
    fun requestsDontCollideWithSectionNames() {
        val sections = TopLevelDestination.entries.map { it.name }.toSet()
        assertTrue(LauncherShortcut.entries.none { it.request in sections })
        assertNull(LauncherShortcut.forRequest("HOME"))
    }

    @Test
    fun aShortcutOpensOverAFormInsteadOfDroppingIt() {
        val typing = TransactionEditorKey(transactionId = "t1")
        val stack = mutableListOf<NavKey>(DashboardKey, typing)

        stack.openRequested(TransactionEditorKey(kind = TransactionEditorKind.EXPENSE))

        // The form being typed is still underneath: Back returns to it.
        assertEquals(listOf(DashboardKey, typing, TransactionEditorKey(kind = TransactionEditorKind.EXPENSE)), stack)
        // The same screen asked for again isn't stacked twice.
        stack.openRequested(TransactionEditorKey(kind = TransactionEditorKind.EXPENSE))
        assertEquals(3, stack.size)
    }

    @Test
    fun alternatingShortcutsMoveTheirScreenUpInsteadOfCopyingIt() {
        val expense = TransactionEditorKey(kind = TransactionEditorKind.EXPENSE)
        val stack = mutableListOf<NavKey>(DashboardKey, expense)

        repeat(3) {
            stack.openRequested(TransactionSearchKey)
            stack.openRequested(expense)
        }

        assertEquals(listOf(DashboardKey, TransactionSearchKey, expense), stack)
    }

    @Test
    fun aSectionAskedForByNameGoesBackToItsRoot() {
        val stack = mutableListOf<NavKey>(DashboardKey, TransactionSearchKey)

        stack.openRequested(null)

        assertEquals(listOf<NavKey>(DashboardKey), stack)
    }
}
