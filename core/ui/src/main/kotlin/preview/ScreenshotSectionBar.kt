package com.usesecuro.core.ui.preview

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.component.FloatingNavBarHost
import com.usesecuro.core.designsystem.component.FloatingNavItem
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

/**
 * The sections of the app's floating bar, in its order, for the screenshot tests. The labels are
 * the English ones (screenshots render in US English), sample data like a preview's; the app's own
 * come from its strings (`TopLevelDestination`).
 */
enum class ScreenshotSection(@DrawableRes val icon: Int, @DrawableRes val selectedIcon: Int, val label: String) {
    HOME(SecuroIcons.DashboardOutlined, SecuroIcons.Dashboard, "Home"),
    TRANSACTIONS(SecuroIcons.Transactions, SecuroIcons.Transactions, "Transactions"),
    PLAN(SecuroIcons.BudgetsOutlined, SecuroIcons.Budgets, "Plan"),
    WEALTH(SecuroIcons.AccountsOutlined, SecuroIcons.Accounts, "Wealth"),
}

/**
 * [content], a section's first screen, as the app shows it on a phone: under the floating bar, with
 * [selected] lit. Wide windows get [content] alone: there the app shows a navigation rail instead.
 */
@Composable
fun ScreenshotSectionBar(
    selected: ScreenshotSection,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    SecuroTheme {
        BoxWithConstraints(modifier) {
            if (maxWidth >= MaterialTheme.dims.layout.navigationRailMinWindowWidth) {
                content(Modifier)
            } else {
                FloatingNavBarHost(
                    items = ScreenshotSection.entries.map { FloatingNavItem(it.icon, it.label, selectedIcon = it.selectedIcon) },
                    selectedIndex = selected.ordinal,
                    onSelect = {},
                ) { contentModifier ->
                    content(contentModifier)
                }
            }
        }
    }
}
