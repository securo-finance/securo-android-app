package com.usesecuro.feature.groups.ui.detail

import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.feature.groups.ui.R
import com.usesecuro.feature.groups.ui.balanceRows
import com.usesecuro.feature.groups.ui.messageRes
import com.usesecuro.feature.groups.ui.spendingSummary
import kotlinx.datetime.toKotlinLocalDate

@Composable
internal fun GroupDetailRoute(
    groupId: String,
    onEdit: () -> Unit,
    onSettleUp: (SettleStart) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GroupDetailViewModel = hiltViewModel<GroupDetailViewModel, GroupDetailViewModel.Factory>(
        key = groupId,
        creationCallback = { it.create(groupId) }),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(uiState.isLoading, uiState.group) {
        if (!uiState.isLoading && uiState.group == null) currentOnBack()
    }
    GroupDetailScreen(
        uiState = uiState,
        actions = GroupDetailActions(
            onRefresh = { viewModel.load(showProgress = true) },
            onSaveMember = viewModel::saveMember,
            onRemoveMember = viewModel::removeMember,
            onSettleUp = onSettleUp,
            onDeleteSettlement = viewModel::deleteSettlement,
            onDismissError = viewModel::dismissError,
        ),
        onEdit = onEdit,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupDetailScreen(
    uiState: GroupDetailUiState,
    actions: GroupDetailActions,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
    // A member dialog shows its own errors (a snackbar would sit behind its window).
    var editingMember by rememberSaveable { mutableStateOf<String?>(null) }
    val dialogOpen = editingMember != null
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_groups_ui_error_offline)
    LaunchedEffect(errorText, dialogOpen) {
        if (errorText != null && !dialogOpen) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            actions.onDismissError()
        }
    }
    LaunchedEffect(uiState.saved) {
        if (uiState.saved > 0) {
            editingMember = null
        }
    }
    val group = uiState.group
    val canEdit = group?.isOwner == true && LocalWorkspaceAccess.current.canWrite
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = group?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    if (canEdit) IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Rounded.Edit,
                            stringResource(R.string.feature_groups_ui_edit)
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (canEdit && group.members.size >= MIN_SETTLE_MEMBERS) {
                SecuroExtendedFab(
                    onClick = {
                        // A single balance to settle: start from it (who pays whom, how much).
                        val only = uiState.balances?.let { balanceRows(group, it) }
                            ?.singleOrNull()
                            ?.takeIf { group.self != null && it.counterpart != null }
                        actions.onSettleUp(
                            only?.let { start(group, it) } ?: SettleStart(
                                group.self?.id,
                                null,
                                null,
                                group.defaultCurrency.value
                            )
                        )
                    },
                    icon = { Icon(Icons.Rounded.Handshake, contentDescription = null) },
                    text = stringResource(R.string.feature_groups_ui_settle_up),
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        if (group == null) {
            ShimmerCards(
                Modifier.padding(padding).padding(dims.spacing.l),
                heights = listOf(
                    dims.skeleton.cardMedium,
                    dims.skeleton.chartSmall,
                    dims.skeleton.chartSmall
                )
            )
        } else {
            SecuroPullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                val rows = uiState.balances?.let { balanceRows(group, it) }
                val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
                val spending = remember(
                    uiState.transactions,
                    group.defaultCurrency
                ) {
                    uiState.transactions?.let {
                        spendingSummary(
                            it,
                            group.defaultCurrency,
                            today
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = dims.spacing.l,
                        end = dims.spacing.l,
                        top = dims.spacing.s,
                        bottom = dims.layout.fabClearance
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    item(key = GroupDetailScreenItem.HEADER.key) { Header(group, rows) }
                    if (uiState.onlineFailed && uiState.balances == null) {
                        item(key = GroupDetailScreenItem.OFFLINE.key) { Note(R.string.feature_groups_ui_needs_connection) }
                    }
                    rows?.let {
                        item(key = GroupDetailScreenItem.BALANCES.key) {
                            BalancesCard(
                                group,
                                it,
                                canEdit,
                                onSettle = { row -> actions.onSettleUp(start(group, row)) })
                        }
                    }
                    item(key = GroupDetailScreenItem.MEMBERS.key) {
                        MembersCard(
                            group,
                            canEdit,
                            onAdd = { editingMember = NEW_MEMBER },
                            onEdit = { editingMember = it.id })
                    }
                    spending?.let {
                        item(key = GroupDetailScreenItem.SPENDING.key) {
                            SpendingCard(
                                it,
                                group,
                                uiState
                            )
                        }
                    }
                    uiState.transactions?.let { transactions ->
                        item(key = GroupDetailScreenItem.TRANSACTIONS.key) {
                            TransactionsCard(
                                transactions.take(RECENT),
                                uiState
                            )
                        }
                    }
                    uiState.settlements?.let {
                        item(key = GroupDetailScreenItem.SETTLEMENTS.key) {
                            SettlementsCard(
                                it,
                                group,
                                canEdit,
                                actions.onDeleteSettlement
                            )
                        }
                    }
                }
            }
        }
    }
    editingMember?.let { id ->
        if (group != null) {
            MemberDialog(
                member = group.members.firstOrNull { it.id == id },
                canBeSelf = group.members.none { it.isSelf && it.id != id },
                saving = uiState.isSaving,
                onSave = { draft -> actions.onSaveMember(id.takeIf { it != NEW_MEMBER }, draft) },
                onRemove = { actions.onRemoveMember(id) },
                onDismiss = {
                    editingMember = null
                    actions.onDismissError()
                },
                error = errorText,
                onClearError = actions.onDismissError,
            )
        }
    }
}

/** Settling up takes someone who pays and someone who is paid. */
private const val MIN_SETTLE_MEMBERS = 2

/** This file's fixed list rows, by key. */
private enum class GroupDetailScreenItem(val key: String) {
    HEADER("header"),
    OFFLINE("offline"),
    BALANCES("balances"),
    MEMBERS("members"),
    SPENDING("spending"),
    TRANSACTIONS("transactions"),
    SETTLEMENTS("settlements"),
}
