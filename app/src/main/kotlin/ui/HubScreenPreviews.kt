package com.usesecuro.securoapp.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.categories.navigation.CategoriesKey
import com.usesecuro.securoapp.R

/** A hub with a module that isn't in the app yet ("Coming soon") and an untitled group. */
private val GroupsWithComingSoon = listOf(
    HubGroup(
        title = R.string.app_hub_group_organize,
        items = listOf(
            HubItem(
                CategoriesKey,
                SecuroIcons.Categories,
                R.string.app_hub_categories,
                R.string.app_hub_categories_body
            ),
            HubItem(null, SecuroIcons.Rules, R.string.app_hub_rules, R.string.app_hub_rules_body),
        ),
    ),
    HubGroup(
        title = null,
        items = listOf(
            HubItem(
                null,
                SecuroIcons.Reports,
                R.string.app_hub_reports,
                R.string.app_hub_reports_body
            )
        ),
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun HubScreenSetupPreview() {
    SecuroTheme {
        HubScreen(title = R.string.app_nav_setup, groups = SetupGroups, onOpen = {})
    }
}

@PreviewLightDark
@Composable
private fun HubScreenComingSoonPreview() {
    SecuroTheme {
        HubScreen(title = R.string.app_nav_setup, groups = GroupsWithComingSoon, onOpen = {})
    }
}

/** The hub with stand-ins for its panes, which get their ViewModels from Hilt in the app. */
@PreviewLightDark
@Composable
private fun AccountsHubScreenPreview() {
    SecuroTheme {
        AccountsHubScreen(
            navigate = {},
            transactionsPane = { _, _, _ ->
                Text(
                    "Transactions of the month",
                    Modifier.padding(MaterialTheme.dims.spacing.l)
                )
            },
            accountsPane = { Text("Accounts", Modifier.padding(MaterialTheme.dims.spacing.l)) },
        )
    }
}
