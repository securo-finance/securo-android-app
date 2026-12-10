package com.usesecuro.feature.goals.ui

import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.Icons
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.ui.fab.SectionFabMenu
import com.usesecuro.core.ui.fab.FabAction
import com.usesecuro.core.designsystem.theme.MovingCell
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.designsystem.component.emptyStateItem
import kotlinx.coroutines.launch
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import com.usesecuro.core.designsystem.component.listSidePadding
import com.usesecuro.core.designsystem.component.listColumns
import com.usesecuro.core.designsystem.component.listColumnGap
import com.usesecuro.core.designsystem.component.fullLineItem
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.component.floatingNavBarPadding
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.feature.goals.navigation.GoalEditorKey
import com.usesecuro.feature.goals.repositoryapi.GoalStatus

@Composable
internal fun GoalsRoute(
    onOpenEditor: (GoalEditorKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    embedded: Boolean = false,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    GoalsScreen(
        embedded = embedded,
        uiState = uiState,
        onSelectFilter = viewModel::selectFilter,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onSetStatus = viewModel::setStatus,
        onDelete = viewModel::delete,
        onDiscard = viewModel::discardLocalChanges,
        onDismissError = viewModel::dismissError,
        onOpenEditor = onOpenEditor,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalsScreen(
    uiState: GoalsUiState,
    onSelectFilter: (GoalFilter) -> Unit,
    onRefresh: () -> Unit,
    onSetStatus: (String, GoalStatus) -> Unit,
    onDelete: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onDismissError: () -> Unit,
    onOpenEditor: (GoalEditorKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    /** Shown as a pane under a section's own bar (Plan), over the floating section bar. */
    embedded: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_goals_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf<String?>(null) }
    // A paused, completed or archived goal leaves the tab: the list says where it went, with a way back.
    // Saved, so a rotation (or the app restored later) still offers the Undo.
    var moved by rememberSaveable(stateSaver = GoalMove.Saver) { mutableStateOf<GoalMove?>(null) }
    val move = moved
    val movedText = move?.let {
        stringResource(R.string.feature_goals_ui_moved_to, stringResource(it.to.filter.labelRes))
    }
    val undoText = stringResource(R.string.feature_goals_ui_undo)
    val latestOnSetStatus by rememberUpdatedState(onSetStatus)
    LaunchedEffect(move) {
        if (move != null && movedText != null) {
            val result = snackbarHostState.showSnackbar(
                movedText,
                // Reaching a goal is the end of a long habit: it gets the success mark.
                tone = if (move.to == GoalStatus.COMPLETED) SnackbarTone.Success else SnackbarTone.Neutral,
                actionLabel = undoText,
                icon = move.action.icon.takeIf { move.to != GoalStatus.COMPLETED },
            )
            if (result == SnackbarResult.ActionPerformed) latestOnSetStatus(move.goalId, move.from)
            moved = null
        }
    }

    val fabMenu = rememberExpandableFabState()
    Scaffold(
        modifier = modifier.closesFabMenuOnOutsideTap(fabMenu),
        // Embedded under the host's bar, which already handles the system bars.
        contentWindowInsets = if (embedded) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!embedded) {
                SecuroTopAppBar(
                    title = stringResource(R.string.feature_goals_ui_title),
                    onBack = onBack
                )
            }
        },
        floatingActionButton = {
            val canWrite = LocalWorkspaceAccess.current.canWrite
            if (embedded) {
                // In Plan: the section's menu, with the agent.
                val add = stringResource(R.string.feature_goals_ui_add)
                SectionFabMenu(
                    actions = listOfNotNull(FabAction(Icons.Rounded.Add, add) { onOpenEditor(GoalEditorKey()) }.takeIf { canWrite }),
                    state = fabMenu,
                    modifier = Modifier.floatingNavBarPadding(),
                )
            } else if (canWrite) {
                SecuroExtendedFab(
                    // Over the floating section bar when embedded in Plan.
                    modifier = if (embedded) Modifier.floatingNavBarPadding() else Modifier,
                    onClick = { onOpenEditor(GoalEditorKey()) },
                    text = stringResource(R.string.feature_goals_ui_add),
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // The tabs are pages: swiping the list moves between them, like tapping a tab.
            val pagerState =
                rememberPagerState(initialPage = uiState.filter.ordinal) { GoalFilter.entries.size }
            val scope = rememberCoroutineScope()
            val latestOnSelectFilter by rememberUpdatedState(onSelectFilter)
            // A settled page selects its filter (which lists its goals).
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { latestOnSelectFilter(GoalFilter.entries[it]) }
            }
            // The filter changed elsewhere (restored state): the pager follows.
            LaunchedEffect(uiState.filter) {
                if (!pagerState.isScrollInProgress && pagerState.settledPage != uiState.filter.ordinal) {
                    pagerState.animateScrollToPage(uiState.filter.ordinal)
                }
            }
            FilterChips(
                selected = pagerState.currentPage,
                onSelect = { scope.launch { pagerState.animateScrollToPage(it.ordinal) } },
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .settleOnWholePage(pagerState),
                key = { it },
            ) { page ->
                // Only the selected filter's page has its goals; the others shimmer until the swipe settles.
                if (page != uiState.filter.ordinal) {
                    ShimmerList(Modifier.padding(top = dims.spacing.l))
                } else {
                    SecuroPullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val goals = uiState.goals
                        // One column, or two on wide windows (a tablet in landscape).
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val columns = dims.listColumns(maxWidth)
                            val side = dims.listSidePadding(maxWidth, columns)
                            val gridState = rememberLazyGridState()
                            ScrollToTopOnReselect(gridState)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                modifier = Modifier.fillMaxSize(),
                                state = gridState,
                                // Room between the tabs and the first goal.
                                contentPadding = PaddingValues(
                                    start = side,
                                    top = dims.spacing.l,
                                    end = side,
                                    // The last goal scrolls clear of the button (and the section bar).
                                    bottom = dims.layout.fabClearance +
                                        if (embedded) dims.layout.floatingNavBarClearance else 0.dp,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(
                                    dims.listColumnGap(
                                        columns
                                    )
                                ),
                            ) {
                                when {
                                    goals == null -> fullLineItem(key = GoalsScreenItem.LOADING.key) { ShimmerList() }
                                    goals.isEmpty() -> emptyStateItem(key = GoalsScreenItem.EMPTY.key, pageHeight = maxHeight) {
                                        GoalsEmptyState(
                                            uiState.filter,
                                            onAdd = { onOpenEditor(GoalEditorKey()) })
                                    }

                                    else -> items(goals, key = { it.id }) { goal ->
                                        // A discarded goal leaves and the ones below glide up into its place.
                                        MovingCell {
                                        GoalRow(
                                            goal = goal,
                                            onClick = { onOpenEditor(GoalEditorKey(goal.id)) },
                                            onActions = { actionsFor = goal.id },
                                            onDiscard = { onDiscard(goal.id) },
                                            asCard = columns > 1,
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

    val selected = uiState.goals?.firstOrNull { it.id == actionsFor }
    if (selected != null) {
        GoalActionsSheet(
            goal = selected,
            onAction = { action ->
                actionsFor = null
                when (action) {
                    GoalAction.EDIT -> onOpenEditor(GoalEditorKey(selected.id))
                    GoalAction.DELETE -> confirmDelete = selected.id
                    else -> action.status?.let {
                        onSetStatus(selected.id, it)
                        moved = GoalMove(selected.id, selected.status, action, serial = (moved?.serial ?: 0L) + 1)
                    }
                }
            },
            onDismiss = { actionsFor = null },
        )
    }
    val deleting = uiState.goals?.firstOrNull { it.id == confirmDelete }
    if (deleting != null) {
        DeleteGoalDialog(
            name = deleting.name,
            onConfirm = {
                confirmDelete = null
                onDelete(deleting.id)
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

/** This file's fixed list rows, by key. */
private enum class GoalsScreenItem(val key: String) {
    LOADING("loading"),
    EMPTY("empty"),
}
