package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.ui.plugin.PluginReportsViewModel
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * Opens transactions for a category (a report drill-down): month `YYYY-MM-01`, category key and,
 * when the reports are narrowed to a single account, that account.
 */

@Composable
internal fun ReportsRoute(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onOpenStatement: () -> Unit = {},
    onOpenPluginReports: () -> Unit = {},
    viewModel: ReportsViewModel = hiltViewModel(),
    pluginReports: PluginReportsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val plugins by pluginReports.reports.collectAsStateWithLifecycle()
    ReportsScreen(
        uiState = uiState,
        onSelectTab = viewModel::selectTab,
        onSelectPreset = viewModel::selectPreset,
        onSelectCustomRange = viewModel::selectCustomRange,
        onStepPeriod = viewModel::stepPeriod,
        onOpenStatement = onOpenStatement,
        onSelectYear = viewModel::selectYear,
        onSelectInterval = viewModel::selectInterval,
        onIncludeEstimate = viewModel::setIncludeEstimate,
        onSelectCompositionView = viewModel::selectCompositionView,
        onApplyFilter = viewModel::applyFilter,
        onOpenFilter = viewModel::reloadCollections,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh() },
        onDismissError = viewModel::dismissError,
        onBack = onBack,
        onOpenPluginReports = onOpenPluginReports.takeIf { !plugins.isNullOrEmpty() },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportsScreen(
    uiState: ReportsUiState,
    onSelectTab: (ReportTab) -> Unit,
    onSelectPreset: (RangePreset) -> Unit,
    onSelectCustomRange: (LocalDate, LocalDate) -> Unit,
    onSelectInterval: (ReportInterval) -> Unit,
    onIncludeEstimate: (Boolean) -> Unit,
    onSelectCompositionView: (CompositionView) -> Unit,
    onApplyFilter: (collectionId: String?, accountIds: Set<String>) -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFilter: () -> Unit = {},
    onStepPeriod: (forward: Boolean) -> Unit = {},
    onSelectYear: (Int) -> Unit = {},
    onOpenStatement: () -> Unit = {},
    onRetry: () -> Unit = onRefresh,
    onBack: (() -> Unit)? = null,
    /** Opens the reports the server's plugins add; `null` when none does. */
    onOpenPluginReports: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.error?.takeIf { uiState.presentation != null }
        ?.let { stringResource(it.messageRes) }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(errorText)
            onDismissError()
        }
    }
    var pickRange by rememberSaveable { mutableStateOf(false) }
    var pickAccounts by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_reports_ui_title),
                onBack = onBack,
                actions = {
                    if (onOpenPluginReports != null) {
                        IconButton(onClick = onOpenPluginReports) {
                            Icon(Icons.Rounded.Extension, contentDescription = stringResource(R.string.feature_reports_ui_plugin_reports))
                        }
                    }
                    // Every report takes an account filter (Securo's account_ids), so it sits in the bar.
                    AccountFilterButton(
                        filter = uiState.filter,
                        accounts = uiState.filterChoices.accounts,
                        onClick = {
                            pickAccounts = true
                            onOpenFilter()
                        },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // The tabs are pages: swiping the content moves between them, like tapping a tab.
            val pagerState =
                rememberPagerState(initialPage = uiState.tab.ordinal) { ReportTab.entries.size }
            val scope = rememberCoroutineScope()
            val latestOnSelectTab by rememberUpdatedState(onSelectTab)
            // A settled page selects its tab (which loads its report).
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { latestOnSelectTab(ReportTab.entries[it]) }
            }
            // The tab changed elsewhere (restored state): the pager follows.
            LaunchedEffect(uiState.tab) {
                if (!pagerState.isScrollInProgress && pagerState.settledPage != uiState.tab.ordinal) {
                    pagerState.animateScrollToPage(uiState.tab.ordinal)
                }
            }
            // Four tabs don't fit a phone's width: they scroll.
            PrimaryScrollableTabRow(
                selectedTabIndex = pagerState.currentPage,
                edgePadding = dims.layout.tabEdgePadding
            ) {
                ReportTab.entries.forEach { tab ->
                    Tab(
                        selected = pagerState.currentPage == tab.ordinal,
                        // Unselected labels in onSurfaceVariant, as Material 3 specifies: only the selected one takes the accent.
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { scope.launch { pagerState.animateScrollToPage(tab.ordinal) } },
                        text = { Text(stringResource(tab.labelRes), maxLines = 1) },
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().settleOnWholePage(pagerState),
                key = { it }) { page ->
                // Only the selected tab has its report; the others shimmer until the swipe settles.
                if (page != uiState.tab.ordinal) {
                    ShimmerCards(
                        Modifier.fillMaxSize().padding(
                            start = dims.spacing.l,
                            top = dims.spacing.m,
                            end = dims.spacing.l
                        ),
                        heights = listOf(
                            dims.skeleton.header,
                            dims.skeleton.chartTall,
                            dims.skeleton.row,
                            dims.skeleton.row
                        ),
                    )
                } else {
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        ReportList(
                            uiState,
                            ReportListActions(
                                onSelectPreset = onSelectPreset,
                                onOpenCustom = { pickRange = true },
                                onSelectInterval = onSelectInterval,
                                onIncludeEstimate = onIncludeEstimate,
                                period = PeriodActions(onStepPeriod, onSelectYear),
                                onRetry = onRetry,
                                onOpenStatement = onOpenStatement,
                                onSelectCompositionView = onSelectCompositionView,
                            ),
                        )
                    }
                }
            }
        }
    }

    if (pickAccounts) {
        ReportFilterSheet(
            choices = uiState.filterChoices,
            filter = uiState.filter,
            onApply = { collectionId, accountIds ->
                pickAccounts = false
                onApplyFilter(collectionId, accountIds)
            },
            onDismiss = { pickAccounts = false },
        )
    }

    if (pickRange) {
        CustomRangeDialog(
            from = uiState.customFrom,
            to = uiState.customTo,
            onDismiss = { pickRange = false },
            onConfirm = { from, to ->
                pickRange = false
                onSelectCustomRange(from, to)
            },
        )
    }
}
