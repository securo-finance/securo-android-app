package com.usesecuro.securoapp.navigation

import com.usesecuro.core.ui.workspace.WorkspaceModules
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.feature.assets.navigation.AssetsKey
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import com.usesecuro.feature.categories.navigation.CategoriesKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import com.usesecuro.feature.goals.navigation.GoalsKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.imports.navigation.StatementImportKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.invoices.navigation.InvoicesKey
import com.usesecuro.feature.payees.navigation.PayeesKey
import com.usesecuro.feature.recurring.navigation.RecurringKey
import com.usesecuro.feature.reports.navigation.ReportsKey
import com.usesecuro.feature.rules.navigation.RulesKey
import com.usesecuro.securoapp.R
import kotlinx.serialization.Serializable

/** Accounts and transactions together, switched with a toggle (spec section 2). */
@Serializable
data object AccountsHubKey : NavKey

/** Reports and assets; goals and recurring; categories, payees, groups, rules and statement import. */
@Serializable
data object SetupKey : NavKey

/**
 * The five main sections in the floating bar (spec section 2), each with its own back stack.
 * [sectionKeys] are the modules opened from the section's first screen (e.g. Reports under
 * Analysis): they keep their state while the user is in other sections, but, like every screen
 * outside the five main ones, they hide the bar.
 */
enum class TopLevelDestination(
    val key: NavKey,
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
    val sectionKeys: Set<NavKey> = emptySet(),
    /** Securo's module ids behind the section: it shows while the workspace has any of them (none: always). */
    val modules: Set<String> = emptySet(),
) {
    DASHBOARD(DashboardKey, SecuroIcons.Dashboard, R.string.app_nav_dashboard),
    ACCOUNTS(AccountsHubKey, SecuroIcons.Accounts, R.string.app_nav_accounts, modules = setOf(WorkspaceModules.TRANSACTIONS, WorkspaceModules.ACCOUNTS)),
    BUDGETS(BudgetsKey, SecuroIcons.Budgets, R.string.app_nav_budgets, modules = setOf(WorkspaceModules.BUDGETS)),
    SETUP(
        SetupKey,
        SecuroIcons.More,
        R.string.app_nav_setup,
        sectionKeys = setOf(ReportsKey, AssetsKey, GoalsKey, RecurringKey, CategoriesKey, PayeesKey, GroupsKey, RulesKey, StatementImportKey(), InvoicesKey, ConnectionsKey)
    ),
    //PREFERENCES(SettingsKey, SecuroIcons.Preferences, R.string.app_nav_preferences),
    ;

    /** Whether the bar offers this section in a workspace showing [shows] modules. */
    fun isShown(shows: (String) -> Boolean): Boolean = modules.isEmpty() || modules.any(shows)

    /** The bar shows only over the section's own first screen. */
    fun showsBarOver(key: NavKey?): Boolean = key == this.key

    companion object {
        /** Whether [key] starts the main app (as opposed to onboarding or sign-in). */
        fun isMainStart(key: NavKey): Boolean = entries.any { it.key == key }
    }
}
