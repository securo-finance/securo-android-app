package com.usesecuro.securoapp.navigation

import com.usesecuro.core.ui.workspace.WorkspaceModules
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.feature.accounts.navigation.AccountsKey
import com.usesecuro.feature.assets.navigation.AssetsKey
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import com.usesecuro.feature.goals.navigation.GoalsKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.invoices.navigation.InvoicesKey
import com.usesecuro.feature.recurring.navigation.RecurringKey
import com.usesecuro.feature.reports.navigation.ReportsKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKind
import com.usesecuro.feature.transactions.navigation.TransactionSearchKey
import com.usesecuro.securoapp.LauncherShortcut
import com.usesecuro.securoapp.R
import com.usesecuro.securoapp.ui.PlanPane
import kotlinx.serialization.Serializable

/** The month's transactions, with search, as a section of its own. */
@Serializable
data object TransactionsSectionKey : NavKey

/** Budgets, the agenda of recurring bills and goals: the weekly review. */
@Serializable
data object PlanKey : NavKey

/** Accounts, assets, reports and split groups: what you have and where it is. */
@Serializable
data object WealthKey : NavKey

/**
 * The four main sections in the floating bar, each named after a task and with its own back stack.
 * Rare configuration (categories, payees, rules, import, connections) lives behind the profile
 * avatar instead of taking a section. [sectionKeys] are the modules opened from the section's first
 * screen (e.g. Reports under Wealth): they keep their state while the user is in other sections,
 * but, like every screen outside the main ones, they hide the bar.
 */
enum class TopLevelDestination(
    val key: NavKey,
    /** Shown while another section is selected: the outline. */
    @DrawableRes val icon: Int,
    /** Shown while the section is selected: the filled glyph. */
    @DrawableRes val selectedIcon: Int,
    @StringRes val label: Int,
    val sectionKeys: Set<NavKey> = emptySet(),
    /** Securo's module ids behind the section: it shows while the workspace has any of them (none: always). */
    val modules: Set<String> = emptySet(),
) {
    HOME(DashboardKey, SecuroIcons.DashboardOutlined, SecuroIcons.Dashboard, R.string.app_nav_home),
    TRANSACTIONS(
        TransactionsSectionKey,
        SecuroIcons.Transactions,
        SecuroIcons.Transactions,
        R.string.app_nav_transactions,
        modules = setOf(WorkspaceModules.TRANSACTIONS),
    ),
    PLAN(
        PlanKey,
        SecuroIcons.BudgetsOutlined,
        SecuroIcons.Budgets,
        R.string.app_nav_plan,
        sectionKeys = setOf(BudgetsKey, RecurringKey, GoalsKey, InvoicesKey),
        modules = setOf(
            WorkspaceModules.BUDGETS,
            WorkspaceModules.RECURRING,
            WorkspaceModules.GOALS,
            WorkspaceModules.INVOICES,
        ),
    ),
    WEALTH(
        WealthKey,
        SecuroIcons.AccountsOutlined,
        SecuroIcons.Accounts,
        R.string.app_nav_wealth,
        sectionKeys = setOf(AccountsKey, AssetsKey, ReportsKey, GroupsKey),
        modules = setOf(
            WorkspaceModules.ACCOUNTS,
            WorkspaceModules.ASSETS,
            WorkspaceModules.REPORTS,
            WorkspaceModules.SPLIT_GROUPS,
        ),
    ),
    ;

    /** Whether the bar offers this section in a workspace showing [shows] modules. */
    fun isShown(shows: (String) -> Boolean): Boolean = modules.isEmpty() || modules.any(shows)

    /** The bar shows only over the section's own first screen. */
    fun showsBarOver(key: NavKey?): Boolean = key == this.key

    companion object {
        /** Whether [key] starts the main app (as opposed to onboarding or sign-in). */
        fun isMainStart(key: NavKey): Boolean = entries.any { it.key == key }

        /**
         * The section and the screen to open for a request from outside the app, by name. Budget
         * alerts still ask for "BUDGETS" (`SECTION_BUDGETS`), which is now Plan's first tab: Plan's
         * root, with that tab selected ([planPaneFor]), not a second Budgets screen on top. A shortcut
         * the active workspace doesn't [allow] (the Quick Settings tile's New expense in a view-only
         * workspace, a pinned shortcut from another role) opens just Home.
         */
        fun forRequest(
            name: String?,
            allow: (LauncherShortcut) -> Boolean = { true },
        ): Pair<TopLevelDestination, NavKey?>? = when (name) {
            LEGACY_BUDGETS -> PLAN to null
            // Launcher shortcuts: the form (or the search) over Home, so Back lands on Home.
            else -> LauncherShortcut.forRequest(name)?.let { HOME to it.screen.takeIf { _ -> allow(it) } }
                ?: entries.firstOrNull { it.name == name }?.let { it to null }
        }

        /** The Plan tab a request selects (a budget alert's Budgets), if any. */
        internal fun planPaneFor(name: String?): PlanPane? = PlanPane.BUDGETS.takeIf { name == LEGACY_BUDGETS }

        /**
         * The launcher shortcut that opens [screen], if any: opening it from inside the app (Home's
         * shortcut row) counts as using that shortcut, so the launcher ranks them by real habit.
         */
        fun shortcutFor(screen: NavKey): LauncherShortcut? = LauncherShortcut.entries.firstOrNull { it.screen == screen }

        private val LauncherShortcut.screen: NavKey
            get() = when (this) {
                LauncherShortcut.EXPENSE -> TransactionEditorKey(kind = TransactionEditorKind.EXPENSE)
                LauncherShortcut.INCOME -> TransactionEditorKey(kind = TransactionEditorKind.INCOME)
                LauncherShortcut.TRANSFER -> TransactionEditorKey(kind = TransactionEditorKind.TRANSFER)
                LauncherShortcut.SEARCH -> TransactionSearchKey
            }

        private const val LEGACY_BUDGETS = "BUDGETS"
    }
}

/**
 * Opens a requested [screen] (a launcher shortcut's or the Quick Settings tile's form or search) on
 * this section's stack. It goes over what is open, so a half-filled form underneath isn't thrown
 * away without its "Discard changes?" (that prompt only answers Back): Back returns to it. A screen
 * already in the stack comes to the top as it is instead of a second copy (two copies would share
 * one form state, and taps between two shortcuts would grow the stack without end). Without a
 * screen (a section asked for by name), the section goes back to its root, as before.
 */
internal fun MutableList<NavKey>.openRequested(screen: NavKey?) {
    if (screen == null) {
        while (size > 1) removeAt(lastIndex)
        return
    }
    if (lastOrNull() == screen) return
    // The root is never moved: it is the section itself.
    val existing = indexOf(screen)
    if (existing > 0) removeAt(existing)
    add(screen)
}
