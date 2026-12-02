package com.usesecuro.securoapp.ui

import com.usesecuro.core.ui.transition.selectionDimmedAlpha
import androidx.compose.ui.graphics.graphicsLayer
import com.usesecuro.core.ui.transition.SELECTION_TRANSITION_MILLIS
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.derivedStateOf
import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.ui.pager.isBetweenPages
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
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
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.feature.accounts.ui.navigation.AccountsPane
import com.usesecuro.feature.assets.navigation.AssetsKey
import com.usesecuro.feature.categories.navigation.CategoriesKey
import com.usesecuro.feature.goals.navigation.GoalsKey
import com.usesecuro.feature.imports.navigation.StatementImportKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.invoices.navigation.InvoicesKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.payees.navigation.PayeesKey
import com.usesecuro.feature.recurring.navigation.RecurringKey
import com.usesecuro.feature.reports.navigation.ReportsKey
import com.usesecuro.feature.rules.navigation.RulesKey
import com.usesecuro.feature.transactions.navigation.TransactionSearchKey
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

internal val SetupGroups = listOf(
    HubGroup(
        title = R.string.app_hub_group_analysis,
        items = listOf(
            HubItem(
                ReportsKey,
                SecuroIcons.Reports,
                R.string.app_hub_reports,
                R.string.app_hub_reports_body,
                module = WorkspaceModules.REPORTS
            ),
            HubItem(
                AssetsKey,
                SecuroIcons.Assets,
                R.string.app_hub_assets,
                R.string.app_hub_assets_body,
                module = WorkspaceModules.ASSETS
            ),
        ),
    ),
    HubGroup(
        title = R.string.app_hub_group_planning,
        items = listOf(
            HubItem(
                GoalsKey,
                SecuroIcons.Goals,
                R.string.app_hub_goals,
                R.string.app_hub_goals_body,
                module = WorkspaceModules.GOALS
            ),
            HubItem(
                RecurringKey,
                SecuroIcons.Repeat,
                R.string.app_hub_recurring,
                R.string.app_hub_recurring_body,
                module = WorkspaceModules.RECURRING
            ),
        ),
    ),
    HubGroup(
        title = R.string.app_hub_group_organize,
        items = listOf(
            HubItem(
                CategoriesKey,
                SecuroIcons.Categories,
                R.string.app_hub_categories,
                R.string.app_hub_categories_body,
                module = WorkspaceModules.CATEGORIES
            ),
            HubItem(
                PayeesKey,
                SecuroIcons.Payees,
                R.string.app_hub_payees,
                R.string.app_hub_payees_body,
                module = WorkspaceModules.PAYEES
            ),
            HubItem(
                GroupsKey,
                SecuroIcons.Groups,
                R.string.app_hub_groups,
                R.string.app_hub_groups_body,
                module = WorkspaceModules.SPLIT_GROUPS
            ),
            HubItem(
                RulesKey,
                SecuroIcons.Rules,
                R.string.app_hub_rules,
                R.string.app_hub_rules_body,
                module = WorkspaceModules.RULES
            ),
            HubItem(
                StatementImportKey(),
                SecuroIcons.Import,
                R.string.app_hub_import,
                R.string.app_hub_import_body,
                module = WorkspaceModules.IMPORT
            ),
            // Securo lists bank connections on its Accounts page, behind the same module.
            HubItem(
                ConnectionsKey,
                SecuroIcons.Bank,
                R.string.app_hub_connections,
                R.string.app_hub_connections_body,
                module = WorkspaceModules.ACCOUNTS
            ),
        ),
    ),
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

/** The first screen of a section that gathers several modules (Setup). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HubScreen(
    @StringRes title: Int,
    groups: List<HubGroup>,
    onOpen: (NavKey) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(title), showProfile = true) }
    ) { padding ->
        val access = LocalWorkspaceAccess.current
        // Only the modules the workspace shows; a group left empty disappears.
        val shown = groups.mapNotNull { all ->
            all.copy(items = all.items.filter { item -> item.module?.let(access::shows) ?: true })
                .takeIf { it.items.isNotEmpty() }
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding), contentAlignment = Alignment.TopCenter
        ) {
            if (maxWidth >= dims.layout.twoColumnMinWidth) {
                // Wide windows (a tablet in landscape): square-like tiles under each section's heading.
                HubTiles(shown, onOpen, bottom = dims.spacing.l + dims.layout.floatingNavBarClearance)
                return@BoxWithConstraints
            }
            Column(
                // Centered, at most the content width, on tablets; the whole width still scrolls.
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).wrapContentWidth()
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

/** The two views of the Accounts section, picked with tabs; [module] is Securo's module id. */
private enum class AccountsView(@StringRes val label: Int, val module: String) {
    TRANSACTIONS(R.string.app_accounts_hub_transactions, WorkspaceModules.TRANSACTIONS),
    ACCOUNTS(R.string.app_accounts_hub_accounts, WorkspaceModules.ACCOUNTS),
}

/**
 * The Accounts section: a [Transactions | Accounts] tab bar over a pager of the two views, like
 * Reports. Swiping moves between them; on Transactions the month pager takes horizontal swipes
 * first, and once it's on the latest month a further swipe left reaches its parent, this pager,
 * so it opens Accounts (and a swipe right from Accounts comes back). Each view keeps its scroll.
 * Searching transactions opens a full-screen search from the top app bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountsHubScreen(
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    transactionsPane: @Composable (
        tabsMoving: Boolean,
        onSelectingChange: (Boolean) -> Unit,
        onSelectionBar: ((@Composable () -> Unit)?) -> Unit,
    ) -> Unit = { moving, onSelectingChange, onSelectionBar ->
        TransactionsPane(
            navigate,
            parentPagerMoving = moving,
            onSelectingChange = onSelectingChange,
            onSelectionBar = onSelectionBar,
        )
    },
    accountsPane: @Composable () -> Unit = { AccountsPane(navigate) },
    onSelectingChange: (Boolean) -> Unit = {},
) {
    // The section only shows when the workspace has at least one of the two.
    val access = LocalWorkspaceAccess.current
    val shown =
        AccountsView.entries.filter { access.shows(it.module) }.ifEmpty { AccountsView.entries }
    val pagerState = rememberPagerState { shown.size }
    val view = shown.getOrElse(pagerState.currentPage) { shown.first() }
    val views = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    // While the tabs slide (or stop between them), the months take no new touches.
    val tabsMoving by remember(pagerState) { derivedStateOf { pagerState.isBetweenPages() } }
    // While transactions are selected, their selection bar takes the place of this bar and the tabs.
    var transactionsSelecting by remember { mutableStateOf(false) }
    // Transactions' selection bar, shown in this bar's place (the two cross-fade, nothing moves).
    var selectionBar by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val selecting = transactionsSelecting && view == AccountsView.TRANSACTIONS
    // The shell hides the section bar too, and shows it again when this screen goes away.
    val reportSelecting by rememberUpdatedState(onSelectingChange)
    LaunchedEffect(selecting) { reportSelecting(selecting) }
    DisposableEffect(Unit) { onDispose { reportSelecting(false) } }
    Scaffold(
        modifier = modifier,
        topBar = {
            // While transactions are selected, their selection bar takes this bar's place: the two
            // have the same height and cross-fade, so the screen below doesn't move.
            val bar = selectionBar
            Crossfade(
                targetState = selecting && bar != null,
                animationSpec = tween(SELECTION_TRANSITION_MILLIS),
                label = "accountsTopBar",
            ) { showSelection ->
                if (showSelection && bar != null) bar() else SecuroTopAppBar(
                    title = stringResource(R.string.app_nav_accounts),
                    showProfile = true,
                    actions = {
                        if (view == AccountsView.TRANSACTIONS) {
                            IconButton(onClick = { navigate(TransactionSearchKey) }) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.app_accounts_hub_search)
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (shown.size > 1) {
                // While selecting, the tabs stay where they are (so nothing below moves), dimmed
                // and inactive like the swipe between them.
                val tabsAlpha = selectionDimmedAlpha(dimmed = selecting)
                PrimaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    modifier = Modifier.graphicsLayer { alpha = tabsAlpha },
                ) {
                    shown.forEachIndexed { index, option ->
                        Tab(
                            selected = pagerState.currentPage == index,
                            enabled = !selecting,
                            // Unselected labels in onSurfaceVariant, as Material 3 specifies: only the selected one takes the accent.
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                            text = { Text(stringResource(option.label)) },
                        )
                    }
                }
            }
            // The other view is built ahead, so a swipe doesn't build it mid-slide (a 31 ms frame on a Pixel 10 Pro).
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth().settleOnWholePage(pagerState),
                beyondViewportPageCount = 1,
                userScrollEnabled = !selecting,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.1f // fastest swipe to avoid gesture collision
                ),
                key = { shown[it].name }
            ) { page ->
                val option = shown[page]
                views.SaveableStateProvider(option.name) {
                    when (option) {
                        AccountsView.TRANSACTIONS -> transactionsPane(
                            tabsMoving,
                            { transactionsSelecting = it },
                            { selectionBar = it },
                        )

                        AccountsView.ACCOUNTS -> accountsPane()
                    }
                }
            }
        }
    }
}
