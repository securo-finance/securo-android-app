package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.designsystem.component.ShimmerTiles
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.compose.ui.state.ToggleableState
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import com.usesecuro.core.ui.transition.selectionFade
import androidx.compose.animation.Crossfade
import com.usesecuro.core.ui.transition.selectionExit
import com.usesecuro.core.ui.transition.selectionEnter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import com.usesecuro.core.designsystem.component.listSidePadding
import com.usesecuro.core.designsystem.component.listColumns
import com.usesecuro.core.designsystem.component.fullLineItem
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.setValue
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceModules
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.ListMotion
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.floatingNavBarPadding
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.ui.month.MonthPager
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.feature.transactions.ui.editor.toRuleSource
import kotlinx.datetime.LocalDate

@Composable
internal fun TransactionsRoute(
    onOpenEditor: (TransactionEditorKey) -> Unit,
    modifier: Modifier = Modifier,
    initialMonth: LocalDate? = null,
    initialFilters: TransactionFilters? = null,
    onBack: (() -> Unit)? = null,
    showTopBar: Boolean = true,
    parentPagerMoving: Boolean = false,
    onCreateRule: ((RuleFromTransaction) -> Unit)? = null,
    onSelectingChange: (Boolean) -> Unit = {},
    onSelectionBar: ((@Composable () -> Unit)?) -> Unit = {},
    hostShowsSelectionBar: Boolean = false,
    // Search in view above the month strip; the section root passes it, other hosts keep their own.
    onOpenSearch: (() -> Unit)? = null,
    onImport: (() -> Unit)? = null,
    viewModel: TransactionsViewModel = hiltViewModel(),
) {
    LaunchedEffect(viewModel) {
        if (initialMonth != null) viewModel.applyInitial(
            initialMonth,
            initialFilters ?: TransactionFilters()
        )
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher = rememberExportLauncher(viewModel::exportSelected)
    // A plain CSV is saved wherever the user chooses: warn before writing it (SECURITY_PENDING #G).
    var confirmExport by rememberSaveable { mutableStateOf(false) }
    // A host showing this list under its own bar swaps that bar (and its tabs) for the selection bar.
    val selecting = uiState.selection.isSelecting && LocalWorkspaceAccess.current.canWrite
    LaunchedEffect(selecting) { onSelectingChange(selecting) }
    val selection = remember(onCreateRule, exportLauncher) {
        SelectionActions(
            onToggle = viewModel::toggleSelection,
            onSelectAll = {
                viewModel.uiState.value.presentation?.let { shown ->
                    viewModel.selectAll(shown.days.flatMap { it.transactions })
                }
            },
            onClear = viewModel::clearSelection,
            onSetCategory = viewModel::setCategory,
            onAddTags = viewModel::addTags,
            onRemoveTags = viewModel::removeTags,
            onMarkPosted = viewModel::markPosted,
            onDelete = viewModel::deleteSelected,
            onAddToGroup = viewModel::addToGroup,
            onLinkTransfer = viewModel::linkAsTransfer,
            onLinkWith = viewModel::linkWith,
            onCreateCounterpart = viewModel::createCounterpart,
            onExport = { confirmExport = true },
            // A rule from the one selected row; the selection ends as the editor opens.
            onCreateRule = onCreateRule?.let { open ->
                { transaction ->
                    viewModel.clearSelection()
                    open(transaction.toRuleSource())
                }
            },
            onDismissOutcome = viewModel::dismissBulkOutcome,
        )
    }
    // A host with its own title bar shows the selection bar in that bar's place (cross-faded, so
    // nothing below moves); the bar reads the latest state each time it's drawn.
    val latest = rememberUpdatedState(uiState)
    val selectionBar: @Composable () -> Unit = remember(selection) {
        {
            TransactionsSelectionBar(
                selection = latest.value.selection,
                categories = latest.value.categoryOptions,
                actions = selection,
                groups = latest.value.groupOptions,
            )
        }
    }
    val reportBar by rememberUpdatedState(onSelectionBar)
    DisposableEffect(selectionBar, hostShowsSelectionBar) {
        if (hostShowsSelectionBar) reportBar(selectionBar)
        onDispose { reportBar(null) }
    }
    TransactionsScreen(
        uiState = uiState,
        onSelectMonth = viewModel::selectMonth,
        onFiltersChange = viewModel::onFiltersChange,
        onClearFilters = viewModel::clearFilters,
        onMarkAllReviewed = viewModel::markAllReviewed,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh() },
        onDismissError = viewModel::dismissError,
        onDiscard = viewModel::discardLocalChanges,
        onOpenEditor = onOpenEditor,
        onBack = onBack,
        showTopBar = showTopBar,
        parentPagerMoving = parentPagerMoving,
        selection = selection,
        modifier = modifier,
        hostShowsSelectionBar = hostShowsSelectionBar,
        onOpenSearch = onOpenSearch,
        onImport = onImport,
        swipe = remember(viewModel) { RowSwipeActions(viewModel::swipeDelete, viewModel::markReviewed, viewModel::swipeHintShown) },
        swipeHintOwed = viewModel.swipeHintOwed.collectAsStateWithLifecycle().value,
    )
    if (confirmExport) {
        CsvExportWarningDialog(
            onConfirm = {
                confirmExport = false
                exportLauncher()
            },
            onDismiss = { confirmExport = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionsScreen(
    uiState: TransactionsUiState,
    onSelectMonth: (LocalDate) -> Unit,
    onFiltersChange: (TransactionFilters) -> Unit,
    onClearFilters: () -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onDiscard: (String) -> Unit,
    onOpenEditor: (TransactionEditorKey) -> Unit,
    modifier: Modifier = Modifier,
    onMarkAllReviewed: () -> Unit = {},
    onRetry: () -> Unit = onRefresh,
    onBack: (() -> Unit)? = null,
    showTopBar: Boolean = true,
    parentPagerMoving: Boolean = false,
    selection: SelectionActions = SelectionActions(),
    hostShowsSelectionBar: Boolean = false,
    onOpenSearch: (() -> Unit)? = null,
    onImport: (() -> Unit)? = null,
    swipe: RowSwipeActions? = null,
    swipeHintOwed: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.error?.takeIf { uiState.fetchedAtEpochMillis != null }
        ?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_transactions_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    val outcomeText = uiState.selection.outcome?.let { bulkOutcomeMessage(it) }
    LaunchedEffect(outcomeText) {
        if (outcomeText != null) {
            snackbarHostState.showSnackbar(outcomeText)
            selection.onDismissOutcome()
        }
    }
    // Viewers can't change transactions, so there's no multi-select.
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val selecting = uiState.selection.isSelecting && canWrite
    BackHandler(enabled = selecting, onBack = selection.onClear)
    // "Select all": on when every row of the month that can be selected is (shared rows can't).
    val allState = remember(uiState.presentation, uiState.selection.selected) {
        val ids = uiState.presentation?.days.orEmpty()
            .flatMap { day -> day.transactions.filterNot { it.isShared }.map { it.id } }
        val chosen = ids.count { it in uiState.selection.selected }
        when {
            ids.isNotEmpty() && chosen == ids.size -> ToggleableState.On
            chosen > 0 -> ToggleableState.Indeterminate
            else -> ToggleableState.Off
        }
    }
    val selfMemberIds = uiState.presentation?.selfMemberIds.orEmpty()
    val selectionTotal = remember(uiState.selection.rows, selfMemberIds) { selectionNet(uiState.selection.rows.values, selfMemberIds) }

    val fabMenu = rememberExpandableFabState()
    Scaffold(
        modifier = modifier.closesFabMenuOnOutsideTap(fabMenu),
        // Embedded under a host's own bar, which already handles the system bars.
        contentWindowInsets = if (showTopBar) ScaffoldDefaults.contentWindowInsets else WindowInsets(
            0
        ),
        topBar = {
            when {
                // The host shows the selection bar in its own bar's place.
                hostShowsSelectionBar -> Unit
                // The title bar and the selection bar have the same height: they cross-fade in
                // place, so nothing below moves.
                showTopBar -> Crossfade(
                    targetState = selecting,
                    animationSpec = selectionFade,
                    label = "transactionsTopBar",
                ) { showSelection ->
                    if (showSelection) {
                        TransactionsSelectionBar(
                            selection = uiState.selection,
                            categories = uiState.categoryOptions,
                            actions = selection,
                            groups = uiState.groupOptions,
                        )
                    } else {
                        SecuroTopAppBar(
                            title = stringResource(R.string.feature_transactions_ui_title),
                            onBack = onBack
                        )
                    }
                }
                // Embedded with no bar above it: the selection bar slides in over the list.
                else -> AnimatedVisibility(
                    visible = selecting,
                    enter = selectionEnter(),
                    exit = selectionExit()
                ) {
                    TransactionsSelectionBar(
                        selection = uiState.selection,
                        categories = uiState.categoryOptions,
                        actions = selection,
                        groups = uiState.groupOptions,
                        // Under a host's bar, which already sits below the status bar.
                        windowInsets = WindowInsets(0),
                    )
                }
            }
        },
        floatingActionButton = {
            when {
                selecting -> Unit
                // The section's first screen (it passes Search): import and add in one menu.
                onOpenSearch != null -> TransactionsSectionFab(
                    state = fabMenu,
                    modifier = Modifier.floatingNavBarPadding(),
                    onAdd = { onOpenEditor(TransactionEditorKey(accountId = uiState.filters.accountId)) }
                        .takeIf { canWrite },
                    onImport = onImport.takeIf { canWrite && LocalWorkspaceAccess.current.shows(WorkspaceModules.IMPORT) },
                )
                canWrite -> SecuroExtendedFab(
                    // The form grows out of this button.
                    modifier = Modifier.floatingNavBarPadding()
                        .then(containerTransformSource(ContainerTransform.NEW_TRANSACTION)),
                    onClick = { onOpenEditor(TransactionEditorKey(accountId = uiState.filters.accountId)) },
                    text = stringResource(R.string.feature_transactions_ui_add),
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
            // Months are pages, as on the Dashboard: a swipe changes the month; the strip follows it.
            MonthPager(
                month = uiState.month,
                lastMonth = if (SHOW_FUTURE_MONTHS) uiState.lastMonth else uiState.currentMonth,
                onMonthChange = onSelectMonth,
                modifier = Modifier.weight(1f),
                // While selecting, the months stay put: the strip is hidden and swipes are off.
                parentPagerMoving = parentPagerMoving || selecting,
                // Search, months and filters slide away while a month is read and return on any
                // scroll up. They stay while selecting ("Select all" is there) and while a filter is
                // on, so a filtered list never shows without saying what it's filtered by.
                hidesHeaderOnScroll = !selecting && !uiState.filters.isActive,
                // Its pinned day headers ("Monday, 7 December") already say the month on top.
                namesMonthWhenHidden = false,
                // The month strip over the filters; while selecting, "Select all" in the same space.
                header = { months, shown, show ->
                    TransactionsHeader(
                        selecting = selecting,
                        allState = allState,
                        total = selectionTotal,
                        onToggleAll = {
                            if (allState == ToggleableState.On) selection.onClear() else selection.onSelectAll()
                        },
                    ) {
                        MonthHeader(months, shown, uiState.month, uiState.currentMonth, show)
                        FilterBar(uiState, onFiltersChange, onClearFilters, onMarkAllReviewed)
                    }
                },
            ) {
                SecuroPullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val presentation = uiState.presentation
                    val gridState = rememberLazyGridState()
                    ScrollToTopOnReselect(gridState)
                    // A transaction just saved for today leads the list: show it, not the row below.
                    KeepNewestRowInView(
                        gridState,
                        presentation?.days?.firstOrNull()?.transactions?.firstOrNull()?.id
                    )
                    // Each day's heading across the width, its transactions under it: rows in one
                    // column on phones, square-like tiles in as many columns as fit on wide windows.
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val tiles = dims.listColumns(maxWidth) > 1
                        val side = if (tiles) dims.spacing.l else dims.listSidePadding(maxWidth, columns = 1)
                        val gap = if (tiles) dims.spacing.m else 0.dp
                        LazyVerticalGrid(
                            columns = if (tiles) GridCells.Adaptive(dims.layout.tileMinWidth) else GridCells.Fixed(1),
                            modifier = Modifier.fillMaxSize(),
                            state = gridState,
                            contentPadding = PaddingValues(
                                start = side,
                                end = side,
                                bottom = dims.layout.fabClearance + dims.layout.floatingNavBarClearance
                            ),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            verticalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            when {
                                presentation == null -> fullLineItem(key = TransactionsScreenKeys.LOADING.key) {
                                    if (tiles) ShimmerTiles(Modifier.padding(top = dims.spacing.s), sections = 2, rows = 1) else ShimmerList()
                                }
                                // Nothing saved for this month and it could not be downloaded.
                                uiState.fetchedAtEpochMillis == null && presentation.monthCount == 0 && uiState.error != null -> emptyStateItem(key = TransactionsScreenKeys.OFFLINE.key, pageHeight = maxHeight) {
                                    MessageState(
                                        title = R.string.feature_transactions_ui_not_cached_title,
                                        body = uiState.error.messageRes,
                                        action = R.string.feature_transactions_ui_retry,
                                        onAction = onRetry,
                                    )
                                }

                                // An empty month offers the fastest way to fill it (a statement brings
                                // in the whole month); adding one by hand stays on the FAB below.
                                presentation.monthCount == 0 && !uiState.isLoading -> emptyStateItem(key = TransactionsScreenKeys.EMPTY.key, pageHeight = maxHeight) {
                                    val canImport = canWrite && onImport != null &&
                                        LocalWorkspaceAccess.current.shows(WorkspaceModules.IMPORT)
                                    MessageState(
                                        title = R.string.feature_transactions_ui_empty_title,
                                        body = when {
                                            canImport -> R.string.feature_transactions_ui_empty_body_import
                                            canWrite -> R.string.feature_transactions_ui_empty_body
                                            else -> R.string.feature_transactions_ui_empty_body_viewer
                                        },
                                        action = R.string.feature_transactions_ui_empty_import.takeIf { canImport },
                                        onAction = { onImport?.invoke() },
                                        sectionIcon = SecuroIcons.Transactions,
                                    )
                                }

                                // The daily triage reached zero: an end point, said as one.
                                presentation.count == 0 && presentation.monthCount > 0 && uiState.filters.isOnlyUnreviewed ->
                                    emptyStateItem(key = TransactionsScreenKeys.CAUGHT_UP.key, pageHeight = maxHeight) {
                                        MessageState(
                                            title = R.string.feature_transactions_ui_caught_up_title,
                                            body = R.string.feature_transactions_ui_caught_up_body,
                                            action = R.string.feature_transactions_ui_show_all,
                                            onAction = onClearFilters,
                                            successIcon = Icons.Rounded.DoneAll,
                                        )
                                    }

                                presentation.count == 0 && presentation.monthCount > 0 -> emptyStateItem(key = TransactionsScreenKeys.NO_MATCH.key, pageHeight = maxHeight) {
                                    MessageState(
                                        title = R.string.feature_transactions_ui_no_match_title,
                                        body = R.string.feature_transactions_ui_no_match_body,
                                        action = R.string.feature_transactions_ui_clear_filters,
                                        onAction = onClearFilters,
                                    )
                                }

                                else -> {
                                    val swipes = swipe != null && canWrite && !selecting && !tiles
                                    val hintId = swipeHintRowId(presentation.days.map { it.transactions }, swipes && swipeHintOwed)
                                    presentation.days.forEach { day ->
                                        stickyHeader(key = "day-${day.date}") { DayHeader(day.date) }
                                        items(day.transactions, key = { it.id }) { transaction ->
                                            val selected =
                                                selecting && transaction.id in uiState.selection.selected
                                            val onClick = {
                                                when {
                                                    !selecting -> onOpenEditor(TransactionEditorKey(transactionId = transaction.id))
                                                    !transaction.isShared -> selection.onToggle(transaction)
                                                }
                                            }
                                            val onLongClick = { selection.onToggle(transaction) }.takeIf { canWrite && !transaction.isShared }
                                            // Rows that a filter, a review or a sync adds or removes
                                            // fade in or out and the others glide to their new place,
                                            // so the eye can follow what changed instead of a jump.
                                            // The transaction's form grows out of its row (not while
                                            // selecting, when a tap ticks the row instead).
                                            val placement = Modifier.animateItem(ListMotion.fadeIn, ListMotion.placement, ListMotion.fadeOut)
                                                .then(containerTransformSource(ContainerTransform.transaction(transaction.id), enabled = !selecting))
                                            if (tiles) {
                                                TransactionTile(
                                                    transaction = transaction,
                                                    onClick = onClick,
                                                    onDiscard = { onDiscard(transaction.id) },
                                                    modifier = placement,
                                                    selecting = selecting,
                                                    selected = selected,
                                                    onLongClick = onLongClick,
                                                )
                                            } else SwipeableTransactionRow(transaction, swipe.takeIf { swipes }, placement, hint = transaction.id == hintId) {
                                                TransactionRow(
                                                    transaction = transaction,
                                                    onClick = onClick,
                                                    onDiscard = { onDiscard(transaction.id) },
                                                    selecting = selecting,
                                                    selected = selected,
                                                    onLongClick = onLongClick,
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
