package com.usesecuro.feature.accounts.ui.list

import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.layout.SectionHeading
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
    showTopBar: Boolean = true,
    onBack: (() -> Unit)? = null,
    viewModel: AccountsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AccountsScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onDismissError = viewModel::dismissRefreshError,
        onOpenAccount = onOpenAccount,
        onAddAccount = onAddAccount,
        showTopBar = showTopBar,
        onBack = onBack,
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
    showTopBar: Boolean = true,
    onBack: (() -> Unit)? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.refreshError?.let { stringResource(it.errorMessageRes()) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_accounts_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText)
            onDismissError()
        }
    }

    Scaffold(
        modifier = modifier,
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
            if (LocalWorkspaceAccess.current.canWrite) {
                SecuroExtendedFab(
                    onClick = onAddAccount,
                    text = stringResource(R.string.feature_accounts_ui_add),
                    modifier = Modifier.floatingNavBarPadding(),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                uiState.isLoading -> ShimmerList(Modifier.fillMaxSize())
                uiState.isEmpty -> EmptyAccounts(onAddAccount)
                else -> AccountsList(uiState, onOpenAccount)
            }
        }
    }
}

@Composable
private fun AccountsList(uiState: AccountsUiState, onOpenAccount: (String) -> Unit) {
    val dims = MaterialTheme.dims
    var showClosed by rememberSaveable { mutableStateOf(false) }
    val rows: LazyListScope.() -> Unit = {
        accountRows(uiState, showClosed, { showClosed = !showClosed }, onOpenAccount)
    }
    val bottom = dims.layout.fabClearance + dims.layout.floatingNavBarClearance
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val netWorth = uiState.netWorth
        if (netWorth != null && maxWidth >= dims.layout.twoColumnMinWidth) {
            // Wide windows (a tablet in landscape): the net worth beside the accounts, like the
            // Dashboard's calendar beside its list.
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = dims.spacing.l,
                            top = dims.spacing.s,
                            end = dims.spacing.l,
                            bottom = bottom
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { NetWorthCard(netWorth) }
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                    // Centered in its half like the list on its own (headings and rows in one band).
                    val side = dims.contentSidePadding(maxWidth)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = side, end = side, bottom = bottom),
                        content = rows,
                    )
                }
            }
        } else {
            // Centered, at most the content width, on tablets; the whole width still scrolls.
            val side = dims.contentSidePadding(maxWidth)
            LazyColumn(
                contentPadding = PaddingValues(start = side, end = side, bottom = bottom),
                modifier = Modifier.fillMaxSize(),
            ) {
                netWorth?.let { figures ->
                    item(key = AccountsScreenItem.NET_WORTH.key) {
                        NetWorthCard(
                            figures,
                            Modifier.padding(
                                start = dims.spacing.l,
                                top = dims.spacing.s,
                                end = dims.spacing.l
                            )
                        )
                    }
                }
                rows()
            }
        }
    }
}

/** The accounts under their headings, then the closed ones behind a toggle. */
private fun LazyListScope.accountRows(
    uiState: AccountsUiState,
    showClosed: Boolean,
    onToggleClosed: () -> Unit,
    onOpenAccount: (String) -> Unit,
) {
    uiState.sections.forEach { section ->
        item(key = section.key()) {
            SectionHeader(
                when (section) {
                    is AccountSection.Manual -> stringResource(R.string.feature_accounts_ui_manual_accounts)
                    is AccountSection.Institution ->
                        section.name
                            ?: stringResource(R.string.feature_accounts_ui_connected_accounts)
                },
            )
        }
        items(section.rows, key = { it.account.id }) { row ->
            AccountRowItem(
                row,
                onOpenAccount
            )
        }
    }
    if (uiState.closed.isNotEmpty()) {
        item(key = AccountsScreenItem.CLOSED_HEADER.key) {
            TextButton(
                onClick = onToggleClosed,
                modifier = Modifier.padding(horizontal = MaterialTheme.dims.spacing.s)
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
                AccountRowItem(
                    row,
                    onOpenAccount
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    val dims = MaterialTheme.dims
    SectionHeading(
        title,
        modifier = Modifier
            .padding(
                start = dims.spacing.l,
                end = dims.spacing.l,
                top = dims.spacing.xl,
                bottom = dims.spacing.s
            ),
    )
}

@Composable
private fun AccountRowItem(row: AccountRow, onOpenAccount: (String) -> Unit) {
    val dims = MaterialTheme.dims
    val account = row.account
    Column {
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
                    color = if (row.dueInDays != null && row.dueInDays <= 3) {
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
private fun EmptyAccounts(onAddAccount: () -> Unit) {
    val dims = MaterialTheme.dims
    // Scrollable so pull-to-refresh still works on an empty list.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            EmptyState(
                message = stringResource(R.string.feature_accounts_ui_empty_body),
                title = stringResource(R.string.feature_accounts_ui_empty_title),
                actionText = if (LocalWorkspaceAccess.current.canWrite) stringResource(R.string.feature_accounts_ui_add) else null,
                onAction = onAddAccount,
                modifier = Modifier.padding(dims.spacing.xxl),
            )
        }
    }
}

private fun AccountSection.key(): String = when (this) {
    is AccountSection.Manual -> "manual"
    is AccountSection.Institution -> "institution-${name.orEmpty()}"
}

/** This file's fixed list rows, by key. */
private enum class AccountsScreenItem(val key: String) {
    NET_WORTH("net-worth"),
    CLOSED_HEADER("closed-header"),
}
