package com.usesecuro.securoapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceModules
import com.usesecuro.feature.accounts.ui.navigation.AccountsPane
import com.usesecuro.securoapp.R

/**
 * Wealth's first screen answers the monthly question on sight: the net worth, then every account
 * with its balance. What is looked at less often (assets, reports, split groups) is one tap away in
 * a row under the net worth, never a page of links to read before any number shows.
 * A workspace without accounts keeps the list of its other entries.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WealthSectionScreen(
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    accountsPane: @Composable (header: @Composable () -> Unit) -> Unit = { header ->
        AccountsPane(navigate, header = header)
    },
) {
    val access = LocalWorkspaceAccess.current
    val shortcuts = WealthMoreItems.filter { item -> item.module?.let(access::shows) ?: true }
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(R.string.app_nav_wealth), showProfile = true) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (access.shows(WorkspaceModules.ACCOUNTS)) {
                accountsPane { if (shortcuts.isNotEmpty()) WealthShortcuts(shortcuts, navigate) }
            } else {
                HubList(WealthGroups, navigate)
            }
        }
    }
}

/**
 * The entries as equal tiles in one row: all visible together (nothing to discover behind a menu),
 * big enough to hit with a thumb, and short, so the accounts start right below.
 */
@Composable
internal fun WealthShortcuts(items: List<HubItem>, onOpen: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        items.forEach { item ->
            val key = item.key ?: return@forEach
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .clickable(role = Role.Button) { onOpen(key) }
                        .padding(horizontal = dims.spacing.s, vertical = dims.spacing.m),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
                ) {
                    // A bare icon, not a tinted tile: these entries sit under the net worth and must
                    // read quieter than it.
                    Icon(painterResource(item.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(item.title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
