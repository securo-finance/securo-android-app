package com.usesecuro.securoapp.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.goals.navigation.GoalsKey
import com.usesecuro.securoapp.R

/** A hub with a module that isn't in the app yet ("Coming soon") and a titled group. */
private val GroupsWithComingSoon = listOf(
    HubGroup(
        title = null,
        items = listOf(
            HubItem(GoalsKey, SecuroIcons.Goals, R.string.app_hub_goals, R.string.app_hub_goals_body),
            HubItem(null, SecuroIcons.Reports, R.string.app_hub_reports, R.string.app_hub_reports_body),
        ),
    ),
    HubGroup(
        title = R.string.app_hub_group_business,
        items = listOf(
            HubItem(null, SecuroIcons.Invoices, R.string.app_hub_invoices, R.string.app_hub_invoices_body)
        ),
    ),
)

/** The section with stand-ins for its panes, which get their ViewModels from Hilt in the app. */
@PreviewLightDark
@LargeTextPreview
@Composable
private fun PlanSectionScreenPreview() {
    SecuroTheme {
        PlanSectionScreen(
            navigate = {},
            pane = { pane ->
                if (pane == PlanPane.MORE) {
                    HubList(PlanMoreGroups, onOpen = {})
                } else {
                    Text(stringResource(pane.label), Modifier.padding(MaterialTheme.dims.spacing.l))
                }
            },
        )
    }
}

@PreviewLightDark
@Composable
private fun PlanSectionScreenMorePreview() {
    SecuroTheme {
        HubList(PlanMoreGroups, onOpen = {})
    }
}

/** The section with a stand-in for its accounts list, which gets its ViewModel from Hilt in the app. */
@PreviewLightDark
@LargeTextPreview
@Composable
private fun WealthSectionScreenPreview() {
    SecuroTheme {
        WealthSectionScreen(
            navigate = {},
            accountsPane = { header ->
                Column(Modifier.padding(MaterialTheme.dims.spacing.l)) {
                    Text("Net worth")
                    header()
                    Text("Accounts")
                }
            },
        )
    }
}

/** Wealth in a workspace without accounts: the list of its other entries. */
@PreviewLightDark
@Composable
private fun HubScreenWealthPreview() {
    SecuroTheme {
        HubScreen(title = R.string.app_nav_wealth, groups = WealthGroups, onOpen = {})
    }
}

@PreviewLightDark
@Composable
private fun HubScreenComingSoonPreview() {
    SecuroTheme {
        HubScreen(title = R.string.app_nav_plan, groups = GroupsWithComingSoon, onOpen = {})
    }
}

/** The section with a stand-in for its list, which gets its ViewModel from Hilt in the app. */
@PreviewLightDark
@Composable
private fun TransactionsSectionScreenPreview() {
    SecuroTheme {
        TransactionsSectionScreen(
            navigate = {},
            transactionsPane = { _, _ ->
                Text("Transactions of the month", Modifier.padding(MaterialTheme.dims.spacing.l))
            },
        )
    }
}
