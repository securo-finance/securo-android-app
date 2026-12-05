package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SecuroNavigationRailPreview() {
    SecuroTheme {
        Surface {
            SecuroNavigationRail(
                items = listOf(
                    FloatingNavItem(SecuroIcons.DashboardOutlined, "Dashboard", selectedIcon = SecuroIcons.Dashboard),
                    FloatingNavItem(SecuroIcons.AccountsOutlined, "Accounts", selectedIcon = SecuroIcons.Accounts, badge = 3),
                    FloatingNavItem(SecuroIcons.BudgetsOutlined, "Budgets", selectedIcon = SecuroIcons.Budgets),
                    FloatingNavItem(SecuroIcons.Setup, "Setup"),
                ),
                selectedIndex = 1,
                onSelect = {},
                modifier = Modifier.height(480.dp),
            )
        }
    }
}
