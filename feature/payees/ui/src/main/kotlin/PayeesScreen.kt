package com.usesecuro.feature.payees.ui

import androidx.activity.compose.BackHandler
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.designsystem.theme.MovingCell
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.component.COMPACT_TILE_RATIO
import com.usesecuro.core.designsystem.component.ShimmerListOrTiles
import com.usesecuro.core.designsystem.component.ShimmerTiles
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.designsystem.component.emptyStateItem
import kotlinx.coroutines.launch
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import com.usesecuro.core.designsystem.component.listSidePadding
import com.usesecuro.core.designsystem.component.listColumns
import com.usesecuro.core.designsystem.component.fullLineItem
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.topbar.SecuroSelectionTopAppBar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.feature.payees.navigation.PayeeDetailKey
import com.usesecuro.feature.payees.navigation.PayeeEditorKey
import com.usesecuro.feature.payees.navigation.PayeeSearchKey

@Composable
internal fun PayeesRoute(
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    viewModel: PayeesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PayeesScreen(
        uiState = uiState,
        actions = PayeesActions(
            onSelectTab = viewModel::selectTab,
            onSort = viewModel::selectSort,
            onRefresh = { viewModel.refresh(showProgress = true) },
            onToggleFavorite = viewModel::toggleFavorite,
            onToggleSelection = viewModel::toggleSelection,
            onClearSelection = viewModel::clearSelection,
            onDelete = viewModel::delete,
            onMerge = viewModel::merge,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onNavigate = onNavigate,
        onBack = onBack,
        modifier = modifier,
    )
}

internal class PayeesActions(
    val onSelectTab: (PayeeTab) -> Unit = {},
    val onSort: (PayeeSort) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onToggleFavorite: (String, Boolean) -> Unit = { _, _ -> },
    val onToggleSelection: (String) -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onDelete: (List<String>) -> Unit = {},
    val onMerge: (String, List<String>) -> Unit = { _, _ -> },
    val onDismissMessage: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PayeesScreen(
    uiState: PayeesUiState,
    actions: PayeesActions,
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = when {
        uiState.merged != null -> stringResource(
            R.string.feature_payees_ui_merged,
            pluralStringResource(
                R.plurals.feature_payees_ui_payees_count,
                uiState.merged.merged + 1,
                uiState.merged.merged + 1
            ),
            pluralStringResource(
                R.plurals.feature_payees_ui_transactions_count,
                uiState.merged.transactionsReassigned,
                uiState.merged.transactionsReassigned
            ),
        )

        uiState.deleted != null -> pluralStringResource(
            R.plurals.feature_payees_ui_deleted,
            uiState.deleted,
            uiState.deleted
        )

        uiState.errorDetail != null -> uiState.errorDetail
        uiState.error != null -> stringResource(uiState.error.messageRes)
        else -> null
    }
    // A merge or delete that went through is done, not a failure.
    val tone = if (uiState.merged != null || uiState.deleted != null) SnackbarTone.Success else SnackbarTone.Error
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_payees_ui_error_offline)
    LaunchedEffect(message) {
        if (message != null) {
            if (offlineNotice.shouldShow(message, offlineText)) snackbarHostState.showSnackbar(message, tone)
            actions.onDismissMessage()
        }
    }
    var merging by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    val selectedPayees = uiState.all.filter { it.id in uiState.selected }
    // Back leaves the selection first, as in Transactions and Rules.
    BackHandler(enabled = uiState.isSelecting) { actions.onClearSelection() }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (uiState.isSelecting) {
                SecuroSelectionTopAppBar(
                    title = pluralStringResource(
                        R.plurals.feature_payees_ui_selected,
                        uiState.selected.size,
                        uiState.selected.size
                    ),
                    onClearSelection = actions.onClearSelection,
                    actions = {
                        IconButton(
                            onClick = { merging = true },
                            enabled = uiState.selected.size >= 2 && !uiState.isWorking
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.MergeType,
                                stringResource(R.string.feature_payees_ui_merge)
                            )
                        }
                        IconButton(onClick = { deleting = true }, enabled = !uiState.isWorking) {
                            Icon(
                                Icons.Rounded.Delete,
                                stringResource(R.string.feature_payees_ui_delete)
                            )
                        }
                    },
                )
            } else {
                SecuroTopAppBar(
                    title = stringResource(R.string.feature_payees_ui_title),
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = { onNavigate(PayeeSearchKey) }) {
                            Icon(
                                Icons.Rounded.Search,
                                stringResource(R.string.feature_payees_ui_search)
                            )
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (LocalWorkspaceAccess.current.canWrite) {
                if (!uiState.isSelecting) {
                    SecuroExtendedFab(
                        onClick = { onNavigate(PayeeEditorKey()) },
                        text = stringResource(R.string.feature_payees_ui_add),
                    )
                }
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // The tabs are pages: swiping the list moves between them, like tapping a tab.
            val tab = uiState.filters.tab
            val pagerState = rememberPagerState(initialPage = tab.ordinal) { PayeeTab.entries.size }
            val scope = rememberCoroutineScope()
            val latestOnSelectTab by rememberUpdatedState(actions.onSelectTab)
            // A settled page selects its tab (which filters the list).
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { latestOnSelectTab(PayeeTab.entries[it]) }
            }
            // The tab changed elsewhere (restored state): the pager follows.
            LaunchedEffect(tab) {
                if (!pagerState.isScrollInProgress && pagerState.settledPage != tab.ordinal) {
                    pagerState.animateScrollToPage(tab.ordinal)
                }
            }
            PayeeTabs(
                selected = pagerState.currentPage,
                onSelect = { scope.launch { pagerState.animateScrollToPage(it.ordinal) } },
                enabled = !uiState.isSelecting,
            )
            HorizontalPager(
                state = pagerState,
                // The selection belongs to this page: no swiping to another while selecting.
                userScrollEnabled = !uiState.isSelecting,
                modifier = Modifier
                    .fillMaxSize()
                    .settleOnWholePage(pagerState),
                key = { it },
            ) { page ->
                Column(Modifier.fillMaxSize()) {
                    // Every page has the sort chip; only the selected tab's page has its payees,
                    // the others shimmer until the swipe settles.
                    SortRow(uiState.filters.sort, onSort = { sorting = true })
                    if (page != tab.ordinal) {
                        ShimmerListOrTiles(heightRatio = COMPACT_TILE_RATIO, headings = false)
                    } else {
                        SecuroPullToRefreshBox(
                            isRefreshing = uiState.isRefreshing,
                            onRefresh = actions.onRefresh,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            val payees = uiState.payees
                            // Rows on phones; square-like cards in as many columns as fit on wide windows.
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                val tiles = dims.listColumns(maxWidth) > 1
                                val side = if (tiles) dims.spacing.l else dims.listSidePadding(maxWidth, columns = 1)
                                val gap = if (tiles) dims.spacing.m else 0.dp
                                LazyVerticalGrid(
                                    columns = if (tiles) GridCells.Adaptive(dims.layout.tileMinWidth) else GridCells.Fixed(1),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = side,
                                        top = if (tiles) dims.spacing.s else 0.dp,
                                        end = side,
                                        bottom = dims.layout.fabClearance
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(gap),
                                    verticalArrangement = Arrangement.spacedBy(gap),
                                ) {
                                    when {
                                        payees == null -> fullLineItem(key = PayeesScreenItem.LOADING.key) {
                                            if (tiles) ShimmerTiles(Modifier.padding(top = dims.spacing.s), heightRatio = COMPACT_TILE_RATIO, headings = false) else ShimmerList()
                                        }
                                        payees.isEmpty() -> emptyStateItem(key = PayeesScreenItem.EMPTY.key, pageHeight = maxHeight) {
                                            EmptyState(
                                                stringResource(if (uiState.all.isEmpty()) R.string.feature_payees_ui_empty else R.string.feature_payees_ui_no_match),
                                                Modifier.contentWidth().padding(dims.spacing.xxl),
                                                icon = if (uiState.all.isEmpty()) painterResource(SecuroIcons.Payees) else null,
                                            )
                                        }

                                        else -> items(payees, key = { it.id }) { payee ->
                                            val onClick = {
                                                if (uiState.isSelecting) {
                                                    actions.onToggleSelection(payee.id)
                                                } else {
                                                    onNavigate(PayeeDetailKey(payee.id))
                                                }
                                            }
                                            val onToggleFavorite = { actions.onToggleFavorite(payee.id, !payee.isFavorite) }
                                            MovingCell {
                                                if (tiles) {
                                                    PayeeTile(
                                                        payee = payee,
                                                        onClick = onClick,
                                                        selecting = uiState.isSelecting,
                                                        selected = payee.id in uiState.selected,
                                                        onLongClick = { actions.onToggleSelection(payee.id) },
                                                        onToggleFavorite = onToggleFavorite,
                                                    )
                                                } else {
                                                    // Centered at the content width, like the list it replaced.
                                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                                        // The payee's detail grows out of its row (not while picking rows).
                                                        PayeeRow(
                                                            payee = payee,
                                                            modifier = containerTransformSource(
                                                                ContainerTransform.payee(payee.id),
                                                                enabled = !uiState.isSelecting,
                                                            ),
                                                            selecting = uiState.isSelecting,
                                                            selected = payee.id in uiState.selected,
                                                            onClick = onClick,
                                                            onLongClick = { actions.onToggleSelection(payee.id) },
                                                            onToggleFavorite = onToggleFavorite,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (merging && selectedPayees.size >= MIN_MERGE_PAYEES) {
        MergeSheet(
            payees = selectedPayees,
            onMerge = { target ->
                merging = false
                actions.onMerge(target.id, selectedPayees.map { it.id }.filter { it != target.id })
            },
            onDismiss = { merging = false },
        )
    }
    if (deleting && selectedPayees.isNotEmpty()) {
        SecuroAlertDialog(
            title = pluralStringResource(
                R.plurals.feature_payees_ui_delete_title,
                selectedPayees.size,
                selectedPayees.size
            ),
            confirmText = stringResource(R.string.feature_payees_ui_delete),
            onConfirm = {
                deleting = false
                actions.onDelete(selectedPayees.map { it.id })
            },
            onDismiss = { deleting = false },
            text = stringResource(R.string.feature_payees_ui_delete_body),
            dismissText = stringResource(R.string.feature_payees_ui_cancel),
            destructive = true,
        )
    }
    if (sorting) {
        SortSheet(
            selected = uiState.filters.sort,
            onSelect = {
                sorting = false
                actions.onSort(it)
            },
            onDismiss = { sorting = false },
        )
    }
}

/** This file's fixed list rows, by key. */
private enum class PayeesScreenItem(val key: String) {
    LOADING("loading"),
    EMPTY("empty"),
}
