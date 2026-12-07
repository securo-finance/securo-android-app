package com.usesecuro.feature.dashboard.ui

import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.compose.ui.graphics.graphicsLayer
import com.usesecuro.core.ui.transition.selectionDimmedAlpha
import com.usesecuro.feature.dashboard.ui.selection.deletedMessage
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelectionBar
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelectionActions
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelection
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.derivedStateOf
import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.ui.pager.isBetweenPages
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroBrandTitle
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroFab
import com.usesecuro.core.designsystem.component.rememberFabScrollVisibility
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.layoutBounds
import com.usesecuro.core.ui.month.MonthStrip
import androidx.compose.ui.Alignment
import androidx.compose.material3.TextButton
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.floatingNavBarPadding
import com.usesecuro.core.ui.month.MonthPager
import com.usesecuro.feature.dashboard.ui.calendar.CalendarActions
import com.usesecuro.feature.dashboard.ui.calendar.CalendarPane
import com.usesecuro.feature.dashboard.ui.calendar.CalendarUiState
import com.usesecuro.feature.dashboard.ui.calendar.CalendarViewModel
import com.usesecuro.feature.dashboard.ui.calendar.CategorySheet
import kotlinx.datetime.LocalDate

@Composable
internal fun DashboardRoute(
    onAddTransaction: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenChart: (month: LocalDate, slice: Int?) -> Unit = { _, _ -> },
    shortcuts: HomeShortcutActions = HomeShortcutActions(),
    viewModel: DashboardViewModel = hiltViewModel(),
    calendarViewModel: CalendarViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val calendar by calendarViewModel.uiState.collectAsStateWithLifecycle()
    val calendarSelection by calendarViewModel.selection.collectAsStateWithLifecycle()
    val view by viewModel.view.collectAsStateWithLifecycle()
    // The calendar follows the month picked above it.
    LaunchedEffect(uiState.month) { calendarViewModel.showMonth(uiState.month) }
    DashboardScreen(
        uiState = uiState,
        onAddTransaction = onAddTransaction,
        onOpenChart = onOpenChart,
        shortcuts = shortcuts,
        view = view,
        onViewChange = viewModel::selectView,
        calendar = calendar,
        calendarActions = CalendarActions(
            onOpenCategories = calendarViewModel::openCategories,
            onCloseCategories = calendarViewModel::closeCategories,
            onSelectCategory = calendarViewModel::selectCategory,
            onSelectFlow = calendarViewModel::selectFlow,
            onSelectDay = calendarViewModel::selectDay,
            onRefresh = { calendarViewModel.refresh(showProgress = true) },
            onOpenTransaction = onOpenTransaction,
            onToggleSelection = calendarViewModel::toggleSelection,
        ),
        calendarSelection = calendarSelection,
        selectionActions = DeleteSelectionActions(
            onToggle = calendarViewModel::toggleSelection,
            onSelectAll = calendarViewModel::selectAll,
            onClear = calendarViewModel::clearSelection,
            onDelete = calendarViewModel::deleteSelected,
            onDismissOutcome = calendarViewModel::dismissDeleted,
        ),
        onSelectMonth = viewModel::selectMonth,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh() },
        onDismissError = viewModel::dismissError,
        onCardShownChange = viewModel::setCardShown,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardScreen(
    uiState: DashboardUiState,
    onSelectMonth: (LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = onRefresh,
    onAddTransaction: () -> Unit = {},
    onOpenChart: (month: LocalDate, slice: Int?) -> Unit = { _, _ -> },
    shortcuts: HomeShortcutActions = HomeShortcutActions(),
    view: DashboardView = DashboardView.STATS,
    onViewChange: (DashboardView) -> Unit = {},
    calendar: CalendarUiState = CalendarUiState(),
    calendarActions: CalendarActions = CalendarActions(),
    calendarSelection: DeleteSelection = DeleteSelection(),
    selectionActions: DeleteSelectionActions = DeleteSelectionActions(),
    onCardShownChange: (DashBoardItemsKeys, Boolean) -> Unit = { _, _ -> },
) {
    val dims = MaterialTheme.dims
    var personalizing by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    // Viewers can't delete, so there's no selection; while one is on, its bar replaces the top bar and the tabs.
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val selecting = canWrite && view == DashboardView.CALENDAR && calendarSelection.isSelecting
    BackHandler(enabled = selecting, onBack = selectionActions.onClear)
    val deletedText = calendarSelection.deleted?.let { deletedMessage(it) }
    LaunchedEffect(deletedText) {
        if (deletedText != null) {
            snackbarHostState.showSnackbar(deletedText)
            selectionActions.onDismissOutcome()
        }
    }
    val errorText = uiState.error?.takeIf { uiState.presentation != null }
        ?.let { stringResource(it.messageRes) }

    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_dashboard_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }

    // The FAB steps aside while the content scrolls down, so it doesn't cover amounts, and while the
    // shortcut row is on screen, which already has Expense one tap away.
    val fab = rememberFabScrollVisibility()
    val shortcutsInView = remember { ShortcutsInView() }
    Scaffold(
        modifier = modifier.nestedScroll(fab.connection),
        topBar = {
            if (selecting) {
                DeleteSelectionBar(
                    selection = calendarSelection,
                    actions = selectionActions,
                    shown = calendar.presentation?.items.orEmpty(),
                )
            } else {
                // Home carries the brand, like the web's sidebar above its dashboard link.
                val title = stringResource(R.string.feature_dashboard_ui_title)
                SecuroTopAppBar(
                    title = { SecuroBrandTitle(screenTitle = title) },
                    showProfile = true
                )
            }
        },
        floatingActionButton = {
            // A view-only workspace can't add transactions.
            if (canWrite && !selecting) {
                val fabVisible = fab.visible && !shortcutsInView.any
                SecuroFab(
                    visible = fabVisible,
                    onClick = onAddTransaction,
                    // The form grows out of this button, only while it shows.
                    modifier = Modifier.floatingNavBarPadding()
                        .then(containerTransformSource(ContainerTransform.NEW_TRANSACTION, enabled = fabVisible))
                ) { iconModifier ->
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.feature_dashboard_ui_add_transaction),
                        modifier = iconModifier,
                    )
                }
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        // [Dashboard | Calendar] tabs over a pager of the two views, like Accounts. Each view pages
        // through months (both follow the same month); on the latest month a further swipe left
        // reaches this pager and opens Calendar.
        val pagerState =
            rememberPagerState(initialPage = view.ordinal) { DashboardView.entries.size }
        val scope = rememberCoroutineScope()
        val latestOnViewChange by rememberUpdatedState(onViewChange)

        // While the tabs slide (or stop between them), the months take no new touches.
        val tabsMoving by remember(pagerState) { derivedStateOf { pagerState.isBetweenPages() } }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { latestOnViewChange(DashboardView.entries[it]) }
        }
        LaunchedEffect(view) {
            if (pagerState.settledPage != view.ordinal) pagerState.animateScrollToPage(view.ordinal)
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            // While calendar transactions are selected the tabs stay in place, dimmed and off.
            val tabsAlpha = selectionDimmedAlpha(dimmed = selecting)
            PrimaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                modifier = Modifier.graphicsLayer { alpha = tabsAlpha },
            ) {
                DashboardView.entries.forEach { option ->
                    Tab(
                        selected = pagerState.currentPage == option.ordinal,
                        enabled = !selecting,
                        // Unselected labels in onSurfaceVariant, as Material 3 specifies: only the selected one takes the accent.
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { scope.launch { pagerState.animateScrollToPage(option.ordinal) } },
                        text = { Text(stringResource(option.label)) },
                    )
                }
            }
            // The other view is built ahead, so a swipe doesn't build it mid-slide (a 31 ms frame on a Pixel 10 Pro).
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth().settleOnWholePage(pagerState)
                    .layoutBounds(shortcutsInView.viewport),
                beyondViewportPageCount = 1,
                userScrollEnabled = !selecting,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.1f // fastest swipe to avoid gesture collision
                ),
                key = { it }
            ) { page ->
                when (DashboardView.entries[page]) {
                    DashboardView.STATS -> {
                        // Months are pages: a swipe moves only the month's content; the month strip follows it.
                        MonthPager(
                            month = uiState.month,
                            lastMonth = uiState.latestMonth,
                            onMonthChange = onSelectMonth,
                            modifier = Modifier.fillMaxSize(),
                            parentPagerMoving = tabsMoving,
                            monthsBack = MONTHS_BACK,
                            // Home is several screens long: reading down, the strip gives its height back.
                            hidesHeaderOnScroll = true,
                            // The strip, and a way back to the latest month once another one is open (like Transactions).
                            header = { months, shown, show ->
                                Column(
                                    Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    MonthStrip(
                                        months = months,
                                        selected = shown,
                                        onSelect = show,
                                        modifier = Modifier.padding(vertical = dims.spacing.xs)
                                    )
                                    // Follows the settled month, so the pages don't change height mid-swipe.
                                    if (uiState.month != uiState.latestMonth) {
                                        TextButton(onClick = { show(uiState.latestMonth) }) {
                                            Text(
                                                stringResource(R.string.feature_dashboard_ui_this_month)
                                            )
                                        }
                                    }
                                }
                            },
                            placeholder = { MonthPlaceholder() },
                        ) {
                            SecuroPullToRefreshBox(
                                isRefreshing = uiState.isRefreshing,
                                onRefresh = onRefresh,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                // The shortcut row reports here, so the + button steps aside while it shows.
                                CompositionLocalProvider(LocalShortcutsInView provides shortcutsInView) {
                                    MonthContent(uiState, onRetry, onOpenChart, shortcuts, onPersonalize = { personalizing = true })
                                }
                            }
                        }
                    }

                    DashboardView.CALENDAR -> {
                        CalendarPane(
                            uiState = calendar,
                            actions = calendarActions.copyWith(onSelectMonth, canSelect = canWrite),
                            month = uiState.month,
                            latestMonth = uiState.latestMonth,
                            selected = calendarSelection.selected.takeIf { canWrite }.orEmpty(),
                        )
                    }
                }
            }
        }
    }

    if (personalizing) {
        PersonalizeHomeSheet(
            hidden = uiState.hiddenCards,
            onShownChange = onCardShownChange,
            onDismiss = { personalizing = false },
        )
    }

    if (view == DashboardView.CALENDAR && calendar.pickingCategory) {
        CategorySheet(
            calendar,
            onSelect = calendarActions.onSelectCategory,
            onDismiss = calendarActions.onCloseCategories
        )
    }
}

/** The Dashboard's two views of a month. */
internal enum class DashboardView(val label: Int) {
    STATS(R.string.feature_dashboard_ui_title),
    CALENDAR(R.string.feature_dashboard_ui_view_calendar),
}

/** Ten years of months can be browsed; the last page is the current month. */
private const val MONTHS_BACK = 119

/** The calendar's actions with the Dashboard's month change; no selection for viewers. */
private fun CalendarActions.copyWith(onSelectMonth: (LocalDate) -> Unit, canSelect: Boolean) =
    CalendarActions(
        onOpenCategories = onOpenCategories,
        onCloseCategories = onCloseCategories,
        onSelectCategory = onSelectCategory,
        onSelectFlow = onSelectFlow,
        onSelectDay = onSelectDay,
        onRefresh = onRefresh,
        onOpenTransaction = onOpenTransaction,
        onToggleSelection = onToggleSelection.takeIf { canSelect },
        onSelectMonth = onSelectMonth,
    )
