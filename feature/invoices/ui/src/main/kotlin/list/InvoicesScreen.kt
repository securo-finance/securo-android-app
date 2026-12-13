package com.usesecuro.feature.invoices.ui.list

import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.Icons
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.ui.fab.SectionFabMenu
import com.usesecuro.core.ui.fab.FabAction
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.compose.foundation.layout.Arrangement
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.component.floatingNavBarPadding
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText

@Composable
internal fun InvoicesRoute(
    onOpen: (String) -> Unit,
    onCreate: (payable: Boolean) -> Unit,
    onSettings: () -> Unit,
    onSchedules: () -> Unit,
    onProducts: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    embedded: Boolean = false,
    viewModel: InvoicesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    InvoicesScreen(
        uiState = uiState,
        actions = InvoicesActions(
            onRefresh = { viewModel.refresh(showProgress = true) },
            onRetry = { viewModel.refresh() },
            onDirection = viewModel::selectDirection,
            onFilter = viewModel::selectFilter,
            onYear = viewModel::selectYear,
            onLoadMore = viewModel::loadMore,
            onOpen = onOpen,
            onCreate = { onCreate(uiState.direction == InvoiceDirection.PAYABLE) },
            onSettings = onSettings,
            onSchedules = onSchedules,
            onProducts = onProducts,
            onDismissMessage = viewModel::dismissMessage,
        ),
        modifier = modifier,
        onBack = onBack,
        embedded = embedded,
    )
}

/** What the list screen can ask for. */
internal class InvoicesActions(
    val onRefresh: () -> Unit,
    val onRetry: () -> Unit,
    val onDirection: (InvoiceDirection) -> Unit,
    val onFilter: (InvoiceFilter) -> Unit,
    val onYear: (Int?) -> Unit,
    val onLoadMore: () -> Unit,
    val onOpen: (String) -> Unit,
    val onCreate: () -> Unit,
    val onSettings: () -> Unit,
    /** The recurring agreements. */
    val onSchedules: () -> Unit,
    /** The product catalog. */
    val onProducts: () -> Unit,
    val onDismissMessage: () -> Unit,
)

/**
 * Invoices of a business workspace: money to collect (receivable) or bills to pay (payable), the
 * summary with aging, the year and state filters, and the invoices, a page at a time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InvoicesScreen(
    uiState: InvoicesUiState,
    actions: InvoicesActions,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    /** Shown as a pane under a section's own bar (Plan), over the floating section bar. */
    embedded: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { invoicesErrorText(it) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_invoices_ui_error_offline)
    LaunchedEffect(message) {
        if (message != null) {
            if (offlineNotice.shouldShow(message, offlineText)) snackbarHostState.showSnackbar(message, SnackbarTone.Error)
            actions.onDismissMessage()
        }
    }
    val canCreate = LocalWorkspaceAccess.current.canWrite && !uiState.isNotAvailable
    val listState = rememberLazyListState()
    if (embedded) ScrollToTopOnReselect(listState)
    val fabMenu = rememberExpandableFabState()
    Scaffold(
        modifier = modifier.closesFabMenuOnOutsideTap(fabMenu),
        // Embedded under the host's bar, which already handles the system bars.
        contentWindowInsets = if (embedded) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!embedded) {
                SecuroTopAppBar(
                    title = stringResource(R.string.feature_invoices_ui_title),
                    onBack = onBack
                ) {
                    if (!uiState.isNotAvailable) InvoiceToolButtons(actions)
                }
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (embedded) {
                // In Plan: the section's menu, with the agent.
                val create = stringResource(R.string.feature_invoices_ui_new)
                SectionFabMenu(
                    actions = listOfNotNull(FabAction(Icons.Rounded.Add, create, actions.onCreate).takeIf { canCreate }),
                    state = fabMenu,
                    modifier = Modifier.floatingNavBarPadding(),
                )
            } else if (canCreate) {
                SecuroExtendedFab(
                    // Over the floating section bar when embedded in Plan.
                    modifier = if (embedded) Modifier.floatingNavBarPadding() else Modifier,
                    onClick = actions.onCreate,
                    text = stringResource(R.string.feature_invoices_ui_new),
                )
            }
        },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val side = dims.spacing.l + dims.contentSidePadding(maxWidth)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = side,
                        end = side,
                        top = dims.spacing.s,
                        // The last invoice scrolls clear of the button (and the section bar).
                        bottom = dims.layout.fabClearance + if (embedded) dims.layout.floatingNavBarClearance else 0.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    invoiceListItems(uiState, actions, embedded)
                }
            }
        }
    }
}

/** Everything the list shows, from the direction switch to the last page. */
private fun LazyListScope.invoiceListItems(uiState: InvoicesUiState, actions: InvoicesActions, embedded: Boolean) {
    if (uiState.isNotAvailable) {
        emptyStateItem(key = InvoicesScreenItem.NOT_AVAILABLE.key) {
            EmptyState(
                title = stringResource(R.string.feature_invoices_ui_not_available_title),
                message = stringResource(R.string.feature_invoices_ui_not_available),
                actionText = stringResource(R.string.feature_invoices_ui_check_again),
                onAction = actions.onRetry,
                modifier = Modifier.fillMaxWidth()
                    .padding(top = MaterialTheme.dims.layout.loadingTop),
            )
        }
        return
    }
    item(key = InvoicesScreenItem.DIRECTION.key) {
        if (embedded) {
            // No bar of its own: the agreements, products and settings sit beside the switch.
            Row(verticalAlignment = Alignment.CenterVertically) {
                DirectionToggle(uiState.direction, actions.onDirection, Modifier.weight(1f))
                InvoiceToolsMenu(actions)
            }
        } else {
            DirectionToggle(uiState.direction, actions.onDirection)
        }
    }
    uiState.summary?.let { summary ->
        item(key = InvoicesScreenItem.SUMMARY.key) {
            SummaryCard(summary, uiState.direction, uiState.primaryCurrency)
        }
    }
    item(key = InvoicesScreenItem.FILTERS.key) {
        FilterBar(uiState, actions.onFilter, actions.onYear)
    }
    invoiceItems(uiState, actions)
}

/** The list itself, or its loading, error and empty states, and the next page as it's reached. */
private fun LazyListScope.invoiceItems(uiState: InvoicesUiState, actions: InvoicesActions) {
    val invoices = uiState.invoices
    when {
        invoices == null && uiState.error != null -> emptyStateItem(key = InvoicesScreenItem.ERROR.key) {
            ErrorState(
                message = invoicesErrorText(uiState.error),
                onRetry = actions.onRetry,
                modifier = Modifier.fillMaxWidth()
            )
        }

        invoices == null -> item(key = InvoicesScreenItem.LOADING.key) { ShimmerList(rows = LOADING_ROWS) }
        invoices.isEmpty() && uiState.nextOffset == null -> emptyStateItem(key = InvoicesScreenItem.EMPTY.key) {
            EmptyState(
                message = stringResource(
                    when {
                        uiState.filter != InvoiceFilter.ALL -> R.string.feature_invoices_ui_empty_filtered
                        uiState.direction == InvoiceDirection.PAYABLE -> R.string.feature_invoices_ui_empty_payable
                        else -> R.string.feature_invoices_ui_empty
                    },
                ),
                actionText = stringResource(R.string.feature_invoices_ui_all_years).takeIf { uiState.year != null && uiState.filter == InvoiceFilter.ALL },
                onAction = { actions.onYear(null) },
                // Right under the filters, not a page's loading gap below them: that gap pushed the
                // message and "All years" down behind the New invoice button and the section bar.
                modifier = Modifier.fillMaxWidth()
                    .padding(top = MaterialTheme.dims.spacing.xl),
            )
        }

        else -> {
            items(invoices, key = { it.id }) { invoice ->
                // A status or year filter glides the invoices that stay into place.
                InvoiceRow(
                    invoice,
                    uiState.settings.numberPrefix,
                    onClick = { actions.onOpen(invoice.id) },
                    modifier = listItemMotion(),
                )
            }
            if (uiState.nextOffset != null) {
                item(key = InvoicesScreenItem.MORE.key) {
                    // Reaching the end of what's listed asks for the next page.
                    LaunchedEffect(uiState.nextOffset) { actions.onLoadMore() }
                    ShimmerList(rows = 1)
                }
            }
        }
    }
}

/** Skeleton rows while the first page loads. */
private const val LOADING_ROWS = 6

/** This file's fixed list rows, by key. */
private enum class InvoicesScreenItem(val key: String) {
    NOT_AVAILABLE("not-available"),
    DIRECTION("direction"),
    SUMMARY("summary"),
    FILTERS("filters"),
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
    MORE("more"),
}
