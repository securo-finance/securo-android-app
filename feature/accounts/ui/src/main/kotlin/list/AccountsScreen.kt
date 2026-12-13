package com.usesecuro.feature.accounts.ui.list

import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.Icons
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.ui.fab.SectionFabMenu
import com.usesecuro.core.ui.fab.FabAction
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.component.ShimmerTiles
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.layout.SectionHeading
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import com.usesecuro.core.designsystem.component.rememberFabScrollVisibility
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.floatingNavBarPadding
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.accounts.ui.R
import com.usesecuro.feature.accounts.ui.component.AccountAvatar
import com.usesecuro.feature.accounts.ui.component.SyncBadge
import com.usesecuro.feature.accounts.ui.component.balanceColor
import com.usesecuro.feature.accounts.ui.component.dueText
import com.usesecuro.feature.accounts.ui.component.errorMessageRes
import com.usesecuro.feature.accounts.ui.component.labelRes

@Composable
internal fun AccountsRoute(
    onOpenAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    modifier: Modifier = Modifier,
    onConnectBank: (() -> Unit)? = null,
    onOpenConnections: (() -> Unit)? = null,
    showTopBar: Boolean = true,
    onBack: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    viewModel: AccountsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AccountsScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onDismissError = viewModel::dismissRefreshError,
        onOpenAccount = onOpenAccount,
        onAddAccount = onAddAccount,
        onConnectBank = onConnectBank,
        onOpenConnections = onOpenConnections,
        showTopBar = showTopBar,
        onBack = onBack,
        header = header,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountsScreen(
    uiState: AccountsUiState,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens Securo's bank connection, offered while there are no accounts yet. */
    onConnectBank: (() -> Unit)? = null,
    /** Opens Bank connections, from a bank section whose connection needs reconnecting. */
    onOpenConnections: (() -> Unit)? = null,
    showTopBar: Boolean = true,
    onBack: (() -> Unit)? = null,
    /** Shown under the net worth (or alone, when there are no accounts yet): a host's own entries. */
    header: (@Composable () -> Unit)? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.refreshError?.let { stringResource(it.errorMessageRes()) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_accounts_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }

    // The FAB steps aside while the content scrolls down, so it doesn't cover amounts.
    val fab = rememberFabScrollVisibility()
    val fabMenu = rememberExpandableFabState()
    Scaffold(
        modifier = modifier.nestedScroll(fab.connection).closesFabMenuOnOutsideTap(fabMenu),
        topBar = {
            if (showTopBar) {
                SecuroTopAppBar(
                    title = stringResource(R.string.feature_accounts_ui_title),
                    onBack = onBack
                )
            }
        },
        // Embedded under a host's own bar, which already handles the system bars.
        contentWindowInsets = if (showTopBar) ScaffoldDefaults.contentWindowInsets else WindowInsets(
            0
        ),
        floatingActionButton = {
            // With no accounts yet, the empty state offers "Add account" beside "Connect a bank".
            val canAdd = LocalWorkspaceAccess.current.canWrite && !uiState.isEmpty
            if (!showTopBar) {
                // Wealth's first screen: the section's menu, with the agent.
                val add = stringResource(R.string.feature_accounts_ui_add)
                SectionFabMenu(
                    actions = listOfNotNull(FabAction(Icons.Rounded.Add, add, onAddAccount).takeIf { canAdd }),
                    state = fabMenu,
                    visible = fab.visible,
                    modifier = Modifier.floatingNavBarPadding(),
                )
            } else if (canAdd) {
                SecuroExtendedFab(
                    visible = fab.visible,
                    onClick = onAddAccount,
                    text = stringResource(R.string.feature_accounts_ui_add),
                    modifier = Modifier.floatingNavBarPadding(),
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                uiState.isLoading -> AccountsLoading()
                uiState.isEmpty -> EmptyAccounts(onAddAccount, onConnectBank.takeIf { uiState.canConnectBank }, header)
                else -> AccountsList(uiState, onOpenAccount, onOpenConnections, header)
            }
        }
    }
}

/** Rows on phones; on wide windows the net worth across the width over square-like tiles, like [AccountsGrid]. */
@Composable
private fun AccountsLoading() {
    val dims = MaterialTheme.dims
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            ShimmerTiles(
                Modifier.padding(start = dims.spacing.l, top = dims.spacing.s, end = dims.spacing.l),
                headers = listOf(dims.skeleton.summary),
            )
        } else {
            ShimmerList(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun AccountsList(
    uiState: AccountsUiState,
    onOpenAccount: (String) -> Unit,
    onOpenConnections: (() -> Unit)?,
    header: (@Composable () -> Unit)?,
) {
    val dims = MaterialTheme.dims
    var showClosed by rememberSaveable { mutableStateOf(false) }
    val rows: LazyListScope.() -> Unit = {
        accountRows(uiState, showClosed, { showClosed = !showClosed }, onOpenAccount, onOpenConnections)
    }
    val bottom = dims.layout.fabClearance + dims.layout.floatingNavBarClearance
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val netWorth = uiState.netWorth
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            // Wide windows (a tablet in landscape): the net worth across the width, then square-like
            // tiles under each section's heading.
            AccountsGrid(uiState, showClosed, { showClosed = !showClosed }, onOpenAccount, bottom, header, onOpenConnections)
        } else {
            // Centered, at most the content width, on tablets; the whole width still scrolls.
            val side = dims.contentSidePadding(maxWidth)
            val listState = rememberLazyListState()
            ScrollToTopOnReselect(listState)
            LazyColumn(
                contentPadding = PaddingValues(start = side, end = side, bottom = bottom),
                modifier = Modifier.fillMaxSize(),
                state = listState,
            ) {
                netWorth?.let { figures ->
                    item(key = AccountsScreenItem.NET_WORTH.key) {
                        NetWorthCard(
                            figures,
                            listItemMotion().padding(
                                start = dims.spacing.l,
                                top = dims.spacing.s,
                                end = dims.spacing.l
                            )
                        )
                    }
                }
                header?.let { content ->
                    item(key = AccountsScreenItem.HEADER.key) {
                        Box(listItemMotion().padding(start = dims.spacing.l, top = dims.spacing.m, end = dims.spacing.l)) {
                            content()
                        }
                    }
                }
                rows()
            }
        }
    }
}

/**
 * The accounts under their headings, then the closed ones behind a toggle. Every row moves with
 * [ListMotion][com.usesecuro.core.designsystem.theme.ListMotion]: the closed accounts fade in under
 * their toggle and an account a sync adds, closes or moves to another section glides there.
 */
private fun LazyListScope.accountRows(
    uiState: AccountsUiState,
    showClosed: Boolean,
    onToggleClosed: () -> Unit,
    onOpenAccount: (String) -> Unit,
    onOpenConnections: (() -> Unit)?,
) {
    uiState.sections.forEach { section ->
        item(key = section.key()) {
            when (section) {
                is AccountSection.Manual ->
                    SectionHeader(stringResource(R.string.feature_accounts_ui_manual_accounts), listItemMotion())
                is AccountSection.Institution -> {
                    val dims = MaterialTheme.dims
                    InstitutionHeading(
                        title = section.name ?: stringResource(R.string.feature_accounts_ui_connected_accounts),
                        health = section.health,
                        onOpenConnections = onOpenConnections,
                        // The Reconnect button brings its own inner padding, so the end edge is tighter.
                        modifier = listItemMotion().padding(
                            start = dims.spacing.l,
                            end = if (section.health == ConnectionHealth.NeedsReconnect) dims.spacing.s else dims.spacing.l,
                            top = dims.spacing.xl,
                            bottom = dims.spacing.s,
                        ),
                    )
                }
            }
        }
        items(section.rows, key = { it.account.id }) { row ->
            AccountRowItem(row, onOpenAccount, listItemMotion())
        }
    }
    if (uiState.closed.isNotEmpty()) {
        item(key = AccountsScreenItem.CLOSED_HEADER.key) {
            TextButton(
                onClick = onToggleClosed,
                modifier = listItemMotion().padding(horizontal = MaterialTheme.dims.spacing.s)
            ) {
                Text(
                    stringResource(
                        if (showClosed) R.string.feature_accounts_ui_hide_closed else R.string.feature_accounts_ui_show_closed,
                        uiState.closed.size,
                    ),
                )
            }
        }
        if (showClosed) {
            items(uiState.closed, key = { it.account.id }) { row ->
                AccountRowItem(row, onOpenAccount, listItemMotion())
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    SectionHeading(
        title,
        modifier = modifier
            .padding(
                start = dims.spacing.l,
                end = dims.spacing.l,
                top = dims.spacing.xl,
                bottom = dims.spacing.s
            ),
    )
}

@Composable
private fun AccountRowItem(row: AccountRow, onOpenAccount: (String) -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val account = row.account
    // The account's detail grows out of this row.
    Column(modifier.then(containerTransformSource(ContainerTransform.account(account.id)))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenAccount(account.id) }
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            AccountAvatar(account)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.bodyLarge,
                    // Two lines before cutting, so large text still shows the name.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val details = listOfNotNull(
                    stringResource(account.type.labelRes),
                    account.maskedNumber?.let { "•••• $it" },
                    dueText(row.dueInDays),
                ).joinToString(" · ")
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.dueInDays != null && row.dueInDays <= DUE_SOON_DAYS) {
                        SecuroTheme.extendedColors.warning
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (account.syncState != SyncState.SYNCED) SyncBadge(account.syncState)
            }
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(
                    money = account.currentBalance,
                    style = MaterialTheme.typography.bodyLarge,
                    color = balanceColor(account),
                )
                // A card on a shared line leads with its own open bill (the line's balance is the whole contract's).
                val secondary = account.openBill
                    ?.let { stringResource(R.string.feature_accounts_ui_open_bill) to it }
                    ?: account.creditCard?.availableCredit
                        ?.let { stringResource(R.string.feature_accounts_ui_available_short) to it }
                    ?: account.balanceInPrimaryCurrency?.let { null to it }
                if (secondary != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                        secondary.first?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        MoneyText(
                            money = secondary.second,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = dims.layout.dividerInset),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun EmptyAccounts(
    onAddAccount: () -> Unit,
    onConnectBank: (() -> Unit)?,
    header: (@Composable () -> Unit)?,
) {
    val dims = MaterialTheme.dims
    val canWrite = LocalWorkspaceAccess.current.canWrite
    // Scrollable so pull-to-refresh still works on an empty list.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = if (header == null) Arrangement.Center else Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // A host's entries stay on top: a workspace with no account yet may still track assets.
        header?.let { content ->
            item(key = AccountsScreenItem.HEADER.key) {
                Box(Modifier.padding(start = dims.spacing.l, top = dims.spacing.m, end = dims.spacing.l)) { content() }
            }
        }
        emptyStateItem(key = AccountsScreenItem.EMPTY.key) {
            // The bank first: one connection keeps the accounts and their transactions coming in,
            // while an account added by hand stays empty until someone types into it. Both are
            // outlined and side by side. "Connect a bank" comes only when the server has a
            // provider ready; otherwise "Add account" stands alone, with nothing said about why.
            EmptyState(
                message = stringResource(R.string.feature_accounts_ui_empty_body),
                title = stringResource(R.string.feature_accounts_ui_empty_title),
                actionText = stringResource(R.string.feature_accounts_ui_connect_bank).takeIf { canWrite && onConnectBank != null },
                onAction = onConnectBank,
                secondaryActionText = stringResource(R.string.feature_accounts_ui_add).takeIf { canWrite },
                onSecondaryAction = onAddAccount,
                modifier = Modifier.padding(dims.spacing.xxl),
                icon = painterResource(SecuroIcons.Accounts),
            )
        }
    }
}

internal fun AccountSection.key(): String = when (this) {
    is AccountSection.Manual -> "manual"
    is AccountSection.Institution -> "institution-${name.orEmpty()}"
}

/** A bill due within this many days shows its due date in the warning color. */
internal const val DUE_SOON_DAYS = 3

/** This file's fixed list rows, by key. */
private enum class AccountsScreenItem(val key: String) {
    NET_WORTH("net-worth"),
    HEADER("header"),
    CLOSED_HEADER("closed-header"),
    EMPTY("empty"),
}
