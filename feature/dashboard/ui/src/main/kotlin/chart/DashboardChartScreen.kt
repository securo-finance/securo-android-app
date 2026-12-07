package com.usesecuro.feature.dashboard.ui.chart

import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.feature.dashboard.ui.selection.deletedMessage
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelectionBar
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelectionActions
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelection
import com.usesecuro.core.ui.category.CategoryListScreen
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.material3.SnackbarHostState
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.activity.compose.BackHandler
import com.usesecuro.feature.dashboard.ui.NO_SLICE
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.month.formatMonthYear
import com.usesecuro.feature.dashboard.ui.CategoryShare
import com.usesecuro.feature.dashboard.ui.DashboardPresentation
import com.usesecuro.feature.dashboard.ui.DashboardTransactionRow
import com.usesecuro.feature.dashboard.ui.Dot
import com.usesecuro.feature.dashboard.ui.R
import com.usesecuro.feature.dashboard.ui.SpendingDonut
import com.usesecuro.feature.dashboard.ui.rememberCategoryColors
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import kotlinx.datetime.LocalDate

@Composable
internal fun DashboardChartRoute(
    month: LocalDate,
    slice: Int?,
    onBack: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    viewModel: DashboardChartViewModel = hiltViewModel<DashboardChartViewModel, DashboardChartViewModel.Factory>(
        key = month.toString(),
        creationCallback = { factory -> factory.create(month) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val categorizeSkipped by viewModel.categorizeOutcome.collectAsStateWithLifecycle()
    DashboardChartScreen(
        month,
        uiState,
        onBack,
        onOpenTransaction,
        initialSlice = slice,
        selection = selection,
        selectionActions = DeleteSelectionActions(
            onToggle = viewModel::toggleSelection,
            onSelectAll = viewModel::selectAll,
            onClear = viewModel::clearSelection,
            onDelete = viewModel::deleteSelected,
            onDismissOutcome = viewModel::dismissDeleted,
        ),
        categorizeSkipped = categorizeSkipped,
        onSetCategory = viewModel::setCategory,
        onDismissCategorizeOutcome = viewModel::dismissCategorizeOutcome,
    )
}

/**
 * "Spending by category" on its own: the donut as large as fits, its legend, and the transactions of
 * the slice picked (on the donut or the legend; tap again for none).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardChartScreen(
    month: LocalDate,
    uiState: DashboardChartUiState,
    onBack: () -> Unit,
    onOpenTransaction: (String) -> Unit = {},
    /** The slice picked when it opens (tapped in the Dashboard's card); `null` for none. */
    initialSlice: Int? = null,
    selection: DeleteSelection = DeleteSelection(),
    selectionActions: DeleteSelectionActions = DeleteSelectionActions(),
    categorizeSkipped: Boolean = false,
    onSetCategory: (transactionId: String, categoryId: String?) -> Unit = { _, _ -> },
    onDismissCategorizeOutcome: () -> Unit = {},
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val snackbarHostState = remember { SnackbarHostState() }
    // Viewers can't delete, so there's no selection; while one is on, its bar replaces the top bar.
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val selecting = canWrite && selection.isSelecting
    var shownRows by remember { mutableStateOf(emptyList<Transaction>()) }
    // The uncategorized row whose category picker is open, if any.
    var categorizing by remember { mutableStateOf<Transaction?>(null) }
    BackHandler(enabled = selecting, onBack = selectionActions.onClear)
    val deletedText = selection.deleted?.let { deletedMessage(it) }
    LaunchedEffect(deletedText) {
        if (deletedText != null) {
            snackbarHostState.showSnackbar(deletedText)
            selectionActions.onDismissOutcome()
        }
    }
    val categorizeSkippedText = stringResource(R.string.feature_dashboard_ui_categorize_skipped)
    LaunchedEffect(categorizeSkipped) {
        if (categorizeSkipped) {
            snackbarHostState.showSnackbar(categorizeSkippedText)
            onDismissCategorizeOutcome()
        }
    }
    Scaffold(
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
        topBar = {
            if (selecting) {
                DeleteSelectionBar(
                    selection = selection,
                    actions = selectionActions,
                    shown = shownRows
                )
            } else SecuroTopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.feature_dashboard_ui_spending_by_category),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            formatMonthYear(month, locale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                onBack = onBack,
            )
        },
    ) { padding ->
        val p = uiState.presentation
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                p == null && !uiState.isLoaded -> ShimmerCards(
                    heights = listOf(dims.skeleton.chartFull),
                    modifier = Modifier.padding(dims.spacing.l)
                )

                p == null -> Empty()
                p.categories.isEmpty() -> Empty(R.string.feature_dashboard_ui_no_spending)
                else -> Spending(
                    p,
                    uiState.expenses,
                    onOpenTransaction,
                    initialSlice,
                    rowSelection = RowSelection(
                        selected = selection.selected.takeIf { canWrite }.orEmpty(),
                        onToggle = selectionActions.onToggle.takeIf { canWrite },
                        onShownRows = { shownRows = it },
                        onSliceChange = selectionActions.onClear,
                    ),
                    // Writers can categorize an uncategorized row inline, unless a selection is on.
                    onCategorize = if (canWrite && !selecting) ({ categorizing = it }) else null,
                )
            }
        }
    }

    categorizing?.let { transaction ->
        CategoryListScreen(
            selectedId = null,
            options = uiState.categoryOptions,
            onSelect = { option ->
                categorizing = null
                option?.let { onSetCategory(transaction.id, it.id) }
            },
            onDismiss = { categorizing = null },
            searchHint = stringResource(R.string.feature_dashboard_ui_category_search),
            emptyText = stringResource(R.string.feature_dashboard_ui_category_none),
            title = stringResource(R.string.feature_dashboard_ui_set_category),
        )
    }
}

/** The donut, the legend (both pick a slice), then the slice's transactions. */
@Composable
private fun Spending(
    p: DashboardPresentation,
    expenses: List<Transaction>,
    onOpenTransaction: (String) -> Unit,
    initialSlice: Int?,
    rowSelection: RowSelection,
    onCategorize: ((Transaction) -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val colors = rememberCategoryColors(p)
    var selected by rememberSaveable(p.categories.size) {
        mutableIntStateOf(initialSlice?.takeIf { it in p.categories.indices } ?: NO_SLICE)
    }
    val toggle = { index: Int -> selected = if (selected == index) NO_SLICE else index }
    val slice = p.categories.getOrNull(selected)
    val rows = remember(
        slice,
        expenses
    ) { slice?.let { s -> expenses.filter { it.categoryId in s.categoryIds } }.orEmpty() }
    // Another slice ends the selection; Select all takes the rows shown.
    LaunchedEffect(selected) { rowSelection.onSliceChange() }
    LaunchedEffect(rows) { rowSelection.onShownRows(rows) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = dims.spacing.s, bottom = dims.spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = DashboardChartScreenItem.DONUT.key) {
            Box(
                Modifier.padding(horizontal = dims.spacing.l)
                    .widthIn(max = dims.chart.donutMaxWidth).fillMaxWidth().aspectRatio(1f),
                Alignment.Center
            ) {
                SpendingDonut(p, colors, selected, toggle, Modifier.fillMaxSize(), large = true)
            }
        }
        item(key = DashboardChartScreenItem.LEGEND.key) { Legend(p, colors, selected, toggle) }
        sliceTransactions(slice, colors.getOrNull(selected), rows, onOpenTransaction, rowSelection, onCategorize)
    }
}

@Composable
private fun Legend(
    p: DashboardPresentation,
    colors: List<androidx.compose.ui.graphics.Color>,
    selected: Int,
    toggle: (Int) -> Unit
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val otherLabel = stringResource(R.string.feature_dashboard_ui_other)
    val uncategorizedLabel = stringResource(R.string.feature_dashboard_ui_no_category)
    FlowRow(
        Modifier.padding(horizontal = dims.spacing.l, vertical = dims.spacing.l)
            .widthIn(max = dims.layout.contentMaxWidth).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        p.categories.forEachIndexed { index, share ->
            val isSelected = index == selected
            Row(
                Modifier
                    .clip(CircleShape)
                    .clickable { toggle(index) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = dims.spacing.sPlus, vertical = dims.spacing.xsPlus),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus),
            ) {
                Dot(colors[index])
                Text(
                    "${share.label(otherLabel, uncategorizedLabel)} ${formatPercent(share.share, locale)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else null,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A hint until a slice is picked; then its name, count and rows (or a line when none are on the device). */
private fun LazyListScope.sliceTransactions(
    slice: CategoryShare?,
    color: androidx.compose.ui.graphics.Color?,
    rows: List<Transaction>,
    onOpenTransaction: (String) -> Unit,
    rowSelection: RowSelection,
    onCategorize: ((Transaction) -> Unit)? = null,
) {
    item(key = DashboardChartScreenItem.SLICE_HEADER.key) {
        val dims = MaterialTheme.dims
        Column(
            Modifier.contentWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
        ) {
            if (slice == null) {
                Text(
                    stringResource(R.string.feature_dashboard_ui_chart_pick_slice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                ) {
                    color?.let { Dot(it) }
                    Text(
                        slice.label(
                            other = stringResource(R.string.feature_dashboard_ui_other),
                            uncategorized = stringResource(R.string.feature_dashboard_ui_no_category),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Text(
                    if (rows.isEmpty()) stringResource(R.string.feature_dashboard_ui_chart_slice_none) else pluralStringResource(
                        R.plurals.feature_dashboard_ui_chart_slice_count,
                        rows.size,
                        rows.size
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    items(rows, key = { it.id }) { transaction ->
        val toggle = rowSelection.onToggle?.takeIf { !transaction.isShared }
        // Offered only on uncategorized rows and when no selection is running.
        val setCategory = onCategorize.takeIf { transaction.categoryId == null && rowSelection.selected.isEmpty() }
        DashboardTransactionRow(
            transaction,
            onClick = {
                when {
                    rowSelection.selected.isEmpty() -> onOpenTransaction(transaction.id)
                    toggle != null -> toggle(transaction)
                }
            },
            selected = transaction.id in rowSelection.selected,
            onLongClick = toggle?.let { { it(transaction) } },
            onSetCategory = setCategory?.let { cb -> { cb(transaction) } },
            // The transaction's form grows out of its row (not while selecting).
            modifier = containerTransformSource(
                ContainerTransform.transaction(transaction.id),
                enabled = rowSelection.selected.isEmpty(),
            ),
        )
    }
}

@Composable
private fun Empty(text: Int = R.string.feature_dashboard_ui_chart_empty) {
    val dims = MaterialTheme.dims
    EmptyState(message = stringResource(text), modifier = Modifier.padding(top = dims.spacing.huge))
}

/** This file's fixed list rows, by key. */
private enum class DashboardChartScreenItem(val key: String) {
    DONUT("donut"),
    LEGEND("legend"),
    SLICE_HEADER("slice-header"),
}

/** The slice list's selection: the [selected] ids, [onToggle] (`null` for viewers), and what the screen needs back. */
@Immutable
private class RowSelection(
    val selected: Set<String>,
    val onToggle: ((Transaction) -> Unit)?,
    val onShownRows: (List<Transaction>) -> Unit,
    val onSliceChange: () -> Unit,
)
