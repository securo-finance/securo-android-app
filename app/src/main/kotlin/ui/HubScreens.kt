package com.usesecuro.securoapp.ui

import com.usesecuro.core.ui.transition.selectionFade
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import com.usesecuro.core.ui.workspace.WorkspaceModules
import androidx.compose.foundation.layout.wrapContentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.BadgeSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.feature.accounts.navigation.AccountsKey
import com.usesecuro.feature.assets.navigation.AssetsKey
import com.usesecuro.feature.imports.navigation.StatementImportKey
import com.usesecuro.feature.invoices.navigation.InvoicesKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.reports.navigation.ReportsKey
import com.usesecuro.feature.transactions.ui.navigation.TransactionsPane
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.securoapp.R

/**
 * An entry in a section hub; `key == null` marks a module not in the app yet. [module] is Securo's
 * module id, hidden when the workspace doesn't show it.
 */
internal data class HubItem(
    val key: NavKey?,
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    @StringRes val body: Int,
    val module: String? = null,
)

internal data class HubGroup(@StringRes val title: Int?, val items: List<HubItem>)

/**
 * Plan's "More" pane: business invoices, used now and then, after the weekly review's three panes
 * (budgets, recurring, goals) that the section's switch shows in place.
 */
internal val PlanMoreGroups = listOf(
    // Business workspaces only: the group disappears where the module is off.
    HubGroup(
        title = R.string.app_hub_group_business,
        items = listOf(
            HubItem(
                InvoicesKey,
                SecuroIcons.Invoices,
                R.string.app_hub_invoices,
                R.string.app_hub_invoices_body,
                module = WorkspaceModules.INVOICES
            ),
        ),
    ),
)

/**
 * Wealth's entries besides the accounts: what you own, how it moved over time, and who owes whom
 * (a group's first question is a balance, so it sits next to the accounts).
 */
internal val WealthMoreItems = listOf(
    HubItem(
        AssetsKey,
        SecuroIcons.Assets,
        R.string.app_hub_assets,
        R.string.app_hub_assets_body,
        module = WorkspaceModules.ASSETS
    ),
    HubItem(
        ReportsKey,
        SecuroIcons.Reports,
        R.string.app_hub_reports,
        R.string.app_hub_reports_body,
        module = WorkspaceModules.REPORTS
    ),
    HubItem(
        GroupsKey,
        SecuroIcons.Groups,
        R.string.app_hub_groups,
        R.string.app_hub_groups_body,
        module = WorkspaceModules.SPLIT_GROUPS
    ),
)

/** Wealth as a list, for a workspace without accounts: what you have, then how it moved. */
internal val WealthGroups = listOf(
    HubGroup(
        title = null,
        items = listOf(
            HubItem(
                AccountsKey,
                SecuroIcons.Accounts,
                R.string.app_hub_accounts,
                R.string.app_hub_accounts_body,
                module = WorkspaceModules.ACCOUNTS
            ),
        ) + WealthMoreItems,
    ),
)

/** The first screen of a section that gathers several modules (Plan, Wealth). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HubScreen(
    @StringRes title: Int,
    groups: List<HubGroup>,
    onOpen: (NavKey) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(title), showProfile = true) }
    ) { padding ->
        HubList(groups, onOpen, Modifier.padding(padding))
    }
}

/** A hub's entries as rows (or tiles on wide windows), without a bar: also Plan's "More" pane. */
@Composable
internal fun HubList(groups: List<HubGroup>, onOpen: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val access = LocalWorkspaceAccess.current
    // Only the modules the workspace shows; a group left empty disappears.
    val shown = groups.mapNotNull { all ->
        all.copy(items = all.items.filter { item -> item.module?.let(access::shows) ?: true })
            .takeIf { it.items.isNotEmpty() }
    }
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            // Wide windows (a tablet in landscape): square-like tiles under each section's heading.
            HubTiles(shown, onOpen, bottom = dims.spacing.l + dims.layout.floatingNavBarClearance)
            return@BoxWithConstraints
        }
        val scroll = rememberScrollState()
        ScrollToTopOnReselect(scroll)
        Column(
            // Centered, at most the content width, on tablets; the whole width still scrolls.
            Modifier.fillMaxWidth().verticalScroll(scroll).wrapContentWidth()
                .contentWidth()
                .padding(
                    start = dims.spacing.l,
                    top = dims.spacing.l,
                    end = dims.spacing.l,
                    bottom = dims.spacing.l + dims.layout.floatingNavBarClearance
                ),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
        ) {
            shown.forEach { group ->
                group.title?.let {
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            start = dims.spacing.s,
                            top = dims.spacing.s
                        ).semantics { heading() },
                    )
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    group.items.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(Modifier.padding(start = dims.layout.dividerInsetWide))
                        HubRow(item, onOpen)
                    }
                }
            }
        }
    }
}

@Composable
private fun HubRow(item: HubItem, onOpen: (NavKey) -> Unit) {
    val dims = MaterialTheme.dims
    val key = item.key
    val enabled = key != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (key != null) Modifier.clickable { onOpen(key) } else Modifier)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.mPlus),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        val tint =
            if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        Box(
            Modifier
                .size(dims.avatar.large)
                .background(tint.copy(alpha = HUB_ICON_TINT_ALPHA), RoundedCornerShape(dims.corner.mediumLarge)),
            contentAlignment = Alignment.Center
        )
        {
            Icon(painterResource(item.icon), contentDescription = null, tint = tint)
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(item.title),
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(item.body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (enabled) {
            Icon(
                // Mirrors in right-to-left layouts (Hebrew), like the back arrows.
                Icons.AutoMirrored.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            //Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            StatusBadge(
                stringResource(R.string.app_hub_coming_soon),
                MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                size = BadgeSize.Regular,
            )
        }
    }
}

/**
 * The Transactions section: the month's transactions under the section's bar, with search in it.
 * While transactions are selected, their selection bar takes this bar's place (the two cross-fade,
 * nothing below moves) and the shell hides the section bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionsSectionScreen(
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    transactionsPane: @Composable (
        onSelectingChange: (Boolean) -> Unit,
        onSelectionBar: ((@Composable () -> Unit)?) -> Unit,
    ) -> Unit = { onSelectingChange, onSelectionBar ->
        TransactionsPane(
            navigate,
            onSelectingChange = onSelectingChange,
            onSelectionBar = onSelectionBar,
            // An empty month offers "Import a statement", the same screen as the bar's icon.
            onImport = { navigate(StatementImportKey()) },
        )
    },
    onSelectingChange: (Boolean) -> Unit = {},
) {
    var selecting by remember { mutableStateOf(false) }
    var selectionBar by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val reportSelecting by rememberUpdatedState(onSelectingChange)
    LaunchedEffect(selecting) { reportSelecting(selecting) }
    DisposableEffect(Unit) { onDispose { reportSelecting(false) } }
    Scaffold(
        modifier = modifier,
        topBar = {
            val bar = selectionBar
            Crossfade(
                targetState = selecting && bar != null,
                animationSpec = selectionFade,
                label = "transactionsTopBar",
            ) { showSelection ->
                if (showSelection && bar != null) bar() else SecuroTopAppBar(
                    title = stringResource(R.string.app_nav_transactions),
                    showProfile = true,
                    actions = {
                        // Getting a statement in is a recurring step next to the list it fills,
                        // as on the web, not a setting. An import writes, so a view-only
                        // workspace (or an account being closed) doesn't offer it.
                        val access = LocalWorkspaceAccess.current
                        if (access.canWrite && access.shows(WorkspaceModules.IMPORT)) {
                            IconButton(onClick = { navigate(StatementImportKey()) }) {
                                Icon(
                                    painterResource(SecuroIcons.Import),
                                    contentDescription = stringResource(R.string.app_transactions_import)
                                )
                            }
                        }
                        // Search sits in view at the top of the list (the pane's own field), not here.
                    },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            transactionsPane({ selecting = it }, { selectionBar = it })
        }
    }
}
