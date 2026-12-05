package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun SecuroFloatingNavBarPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            SecuroFloatingNavBar(
                items = listOf(
                    FloatingNavItem(SecuroIcons.DashboardOutlined, "Dashboard", selectedIcon = SecuroIcons.Dashboard),
                    FloatingNavItem(SecuroIcons.AccountsOutlined, "Accounts", selectedIcon = SecuroIcons.Accounts, badge = 3),
                    FloatingNavItem(SecuroIcons.BudgetsOutlined, "Budgets", selectedIcon = SecuroIcons.Budgets),
                    FloatingNavItem(SecuroIcons.Setup, "Setup"),
                ),
                selectedIndex = 0,
                onSelect = {},
                modifier = Modifier.padding(dims.layout.floatingNavBarMargin),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun FloatingNavBarHostPreview() {
    SecuroTheme {
        FloatingNavBarHost(
            items = listOf(
                FloatingNavItem(SecuroIcons.DashboardOutlined, "Dashboard", selectedIcon = SecuroIcons.Dashboard),
                FloatingNavItem(SecuroIcons.AccountsOutlined, "Accounts", selectedIcon = SecuroIcons.Accounts),
                FloatingNavItem(SecuroIcons.BudgetsOutlined, "Budgets", selectedIcon = SecuroIcons.Budgets),
                FloatingNavItem(SecuroIcons.More, "Setup"),
            ),
            selectedIndex = 1,
            onSelect = {},
        ) { contentModifier ->
            Surface(contentModifier) {}
        }
    }
}
