package com.usesecuro.feature.budgets.ui

import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.Icons
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.ui.fab.SectionFabMenu
import com.usesecuro.core.ui.fab.FabAction
import com.usesecuro.core.designsystem.component.ShimmerColumns
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.designsystem.component.SecuroCard
import kotlinx.datetime.plus
import kotlinx.datetime.DateTimeUnit
import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.designsystem.theme.contentSidePadding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.MovingCell
import com.usesecuro.core.ui.badge.BadgeSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import com.usesecuro.core.designsystem.component.rememberFabScrollVisibility
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.floatingNavBarPadding
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.month.MonthPager
import com.usesecuro.core.ui.month.MonthStrip
import com.usesecuro.core.ui.progress.LimitProgressBar
import com.usesecuro.feature.budgets.navigation.BudgetEditorKey
import kotlinx.datetime.LocalDate

@Composable
internal fun BudgetsRoute(
    onOpenEditor: (BudgetEditorKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onNavigate: (NavKey) -> Unit = {},
    embedded: Boolean = false,
    viewModel: BudgetsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BudgetsScreen(
        embedded = embedded,
        uiState = uiState,
        onSelectMonth = viewModel::selectMonth,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onDismissError = viewModel::dismissError,
        onDiscard = viewModel::discardLocalChanges,
        onOpenEditor = onOpenEditor,
        onBack = onBack,
        menu = BudgetsMenuActions(
            onNavigate = onNavigate,
            onCopyToNextMonth = viewModel::copyToNextMonth,
            onCopyFromMonth = viewModel::copyFromMonth,
            onDismissCopied = viewModel::dismissCopied,
        ),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetsScreen(
    uiState: BudgetsUiState,
    onSelectMonth: (LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onDiscard: (String) -> Unit,
    onOpenEditor: (BudgetEditorKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    menu: BudgetsMenuActions = BudgetsMenuActions(),
    /** Shown as a pane under a section's own bar (Plan): no title bar of its own. */
    embedded: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    CopiedMessage(uiState.copied, snackbarHostState, menu.onDismissCopied)
    val errorText = uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_budgets_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    val month = uiState.month.toString()

    // The FAB steps aside while the content scrolls down, so it doesn't cover amounts.
    val fab = rememberFabScrollVisibility()
    val fabMenu = rememberExpandableFabState()
    Scaffold(
        modifier = modifier.nestedScroll(fab.connection).closesFabMenuOnOutsideTap(fabMenu),
        // Embedded under the host's bar, which already handles the system bars.
        contentWindowInsets = if (embedded) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!embedded) {
                SecuroTopAppBar(
                    title = stringResource(R.string.feature_budgets_ui_title),
                    onBack = onBack,
                    // A section's first screen shows the avatar; opened from elsewhere, the back arrow.
                    showProfile = onBack == null,
                )
            }
        },
        floatingActionButton = {
            val canWrite = LocalWorkspaceAccess.current.canWrite
            if (embedded) {
                // In Plan: the section's menu, with the agent.
                val add = stringResource(R.string.feature_budgets_ui_add)
                val planNext = stringResource(R.string.feature_budgets_ui_plan_next_month)
                val nextMonth = uiState.currentMonth.plus(1, DateTimeUnit.MONTH)
                SectionFabMenu(
                    // Under the agent: next month's budgets, then Add budget nearest the button.
                    actions = listOfNotNull(
                        FabAction(Icons.Rounded.EditCalendar, planNext) { onSelectMonth(nextMonth) }
                            .takeIf { uiState.month != nextMonth },
                        FabAction(Icons.Rounded.Add, add) { onOpenEditor(BudgetEditorKey(month)) }.takeIf { canWrite },
                    ),
                    state = fabMenu,
                    visible = fab.visible,
                    modifier = Modifier.floatingNavBarPadding(),
                )
            } else if (canWrite) {
                SecuroExtendedFab(
                    visible = fab.visible,
                    modifier = Modifier.floatingNavBarPadding(),
                    onClick = { onOpenEditor(BudgetEditorKey(month)) },
                    text = stringResource(R.string.feature_budgets_ui_add),
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        // Months are pages, as on the Dashboard: a swipe changes the month; the strip follows it.
        MonthPager(
            month = uiState.month,
            // The strip ends at the current month, like Home's and Transactions'. Next month joins it
            // only while it's open ("Plan next month" in Plan's FAB menu), so budgets planned ahead
            // are seen and edited where they apply.
            lastMonth = if (SHOW_FUTURE_MONTHS) uiState.lastMonth else maxOf(uiState.currentMonth, uiState.month),
            onMonthChange = onSelectMonth,
            modifier = Modifier.fillMaxSize().padding(padding),
            // Under Plan's bar and switch, a month of budgets is longer than the screen: reading down,
            // the strip gives its height back to the rows, and any scroll up brings it back.
            hidesHeaderOnScroll = true,
            header = { months, shown, show ->
                MonthHeader(
                    months,
                    shown,
                    uiState.month,
                    uiState.currentMonth,
                    show
                )
            },
        ) {
            SecuroPullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                val presentation = uiState.presentation
                // Wide content (a tablet in landscape): the budgets in two columns, under the summary.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth >= dims.layout.twoColumnMinWidth
                    val side = if (wide) {
                        ((maxWidth - dims.layout.twoColumnMaxWidth) / 2).coerceAtLeast(dims.spacing.l)
                    } else {
                        dims.contentSidePadding(maxWidth).coerceAtLeast(dims.spacing.l)
                    }
                    val bottom = dims.layout.fabClearance + dims.layout.floatingNavBarClearance
                    // The page left under the month strip, for an empty month's message to center in.
                    val emptyHeight = (maxHeight - dims.spacing.s - bottom).coerceAtLeast(0.dp)
                    val gridState = rememberLazyGridState()
                    ScrollToTopOnReselect(gridState)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (wide) 2 else 1),
                        modifier = Modifier.fillMaxSize(),
                        state = gridState,
                        // Room at the bottom so the button never covers the last row.
                        contentPadding = PaddingValues(
                            start = side,
                            top = dims.spacing.s,
                            end = side,
                            bottom = bottom
                        ),
                        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
                    ) {
                        when {
                            presentation == null -> item(
                                key = BudgetsScreenKeys.LOADING.key,
                                span = FullLine
                            ) {
                                val rows = List(BUDGET_SKELETON_ROWS) { dims.skeleton.row }
                                if (wide) {
                                    // The summary over the budgets' two columns.
                                    ShimmerColumns(listOf(rows, rows), headers = listOf(dims.skeleton.summary))
                                } else {
                                    ShimmerCards(heights = listOf(dims.skeleton.summary) + rows)
                                }
                            }

                            presentation.budgeted.isEmpty() && presentation.unbudgeted.isEmpty() -> item(
                                key = BudgetsScreenKeys.EMPTY.key,
                                span = FullLine,
                            ) {
                                // No "Budgets" heading over nothing: its options sit under the message,
                                // which wide windows center in the whole page.
                                BudgetsEmptyState(
                                    onAdd = { onOpenEditor(BudgetEditorKey(month)) },
                                    modifier = if (wide) Modifier.heightIn(min = emptyHeight) else Modifier,
                                    options = { BudgetsMenu(uiState, menu, asButton = true) },
                                )
                            }

                            else -> budgetItems(
                                presentation,
                                uiState.pace,
                                month,
                                onOpenEditor,
                                onDiscard,
                                options = { BudgetsMenu(uiState, menu, asButton = true) },
                            ) { BudgetsMenu(uiState, menu, asButton = wide) }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.budgetItems(
    p: BudgetsPresentation,
    pace: MonthPace?,
    month: String,
    onOpenEditor: (BudgetEditorKey) -> Unit,
    onDiscard: (String) -> Unit,
    /** The budget options as a button, under the message when there are no budgets. */
    options: @Composable () -> Unit,
    menu: @Composable () -> Unit,
) {
    // When the spending was fetched, above the summary (like the Dashboard), not after every row.
    p.spendingFetchedAtEpochMillis?.let { fetchedAt ->
        item(key = BudgetsScreenKeys.UPDATED.key, span = FullLine) { MovingCell { UpdatedLine(fetchedAt) } }
    }
    if (p.budgeted.isNotEmpty()) {
        if (p.showsSummary) {
            item(key = BudgetsScreenKeys.SUMMARY.key, span = FullLine) { MovingCell { SummaryCard(p, pace) } }
        }
        item(key = BudgetsScreenKeys.BUDGETED_HEADER.key, span = FullLine) {
            MovingCell { SectionHeader(R.string.feature_budgets_ui_section_budgets, action = menu) }
        }
        items(p.budgeted, key = { "${BudgetsScreenKeys.BUDGET.key}-${it.categoryId}" }) { line ->
            MovingCell {
                BudgetRow(
                    line = line,
                    onClick = { onOpenEditor(BudgetEditorKey(month, budgetId = line.budget!!.id)) },
                    onDiscard = { onDiscard(line.budget!!.id) },
                )
            }
        }
        // Without the summary, its note on what the spending counts goes under the only budget.
        if (!p.showsSummary) {
            item(key = BudgetsScreenKeys.PROJECTED_NOTE.key, span = FullLine) {
                MovingCell { ProjectedNote(Modifier.contentWidth()) }
            }
        }
    } else {
        // Spending but no budgets: the message (with the options) instead of an empty "Budgets" heading.
        item(key = BudgetsScreenKeys.NO_BUDGETS.key, span = FullLine) {
            MovingCell { BudgetsEmptyState(onAdd = { onOpenEditor(BudgetEditorKey(month)) }, options = options) }
        }
    }
    if (p.unbudgeted.isNotEmpty()) {
        item(
            key = BudgetsScreenKeys.UNBUDGETED_HEADER.key,
            span = FullLine
        ) { MovingCell { SectionHeader(R.string.feature_budgets_ui_section_unbudgeted) } }
        items(
            p.unbudgeted,
            key = { "${BudgetsScreenKeys.SPENDING.key}-${it.categoryId}" }) { line ->
            MovingCell {
                UnbudgetedRow(line, onSetBudget = { onOpenEditor(BudgetEditorKey(month, categoryId = line.categoryId)) })
            }
        }
    }
}

enum class BudgetsScreenKeys(val key: String) {
    LOADING("loading"),
    EMPTY("empty"),
    SUMMARY("summary"),
    PROJECTED_NOTE("projected-note"),
    BUDGETED_HEADER("budgeted-header"),
    BUDGET("budget"),
    NO_BUDGETS("no-budgets"),
    UNBUDGETED_HEADER("unbudgeted-header"),
    SPENDING("spending"),
    UPDATED("updated")
}

/** The month strip, and a way back to the current month once another one is open. */
@Composable
private fun MonthHeader(
    months: List<LocalDate>,
    shownMonth: LocalDate,
    openMonth: LocalDate,
    currentMonth: LocalDate,
    showMonth: (LocalDate) -> Unit,
) {
    val dims = MaterialTheme.dims
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        MonthStrip(
            months = months,
            selected = shownMonth,
            onSelect = showMonth,
            modifier = Modifier.padding(vertical = dims.spacing.xs)
        )
        // Follows the settled month, so the pages don't change height mid-swipe.
        if (openMonth != currentMonth) {
            TextButton(onClick = { showMonth(currentMonth) }) { Text(stringResource(R.string.feature_budgets_ui_this_month)) }
        }
    }
}

/**
 * Whether the strip also lists the months after the current one (up to a year ahead, for
 * budget planning). Off for now; the ViewModel still accepts those months.
 */
private const val SHOW_FUTURE_MONTHS = false

@Composable
private fun SummaryCard(p: BudgetsPresentation, pace: MonthPace?) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val over = p.remaining.amount.signum() < 0
    SecuroCard(Modifier.contentWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.sPlus)
        ) {
            Text(
                stringResource(R.string.feature_budgets_ui_spent_this_month),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // "of Y" goes under the amount when both don't fit on one line (large text).
            FlowRow(
                itemVerticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
            ) {
                MoneyText(p.totalSpent, style = MaterialTheme.typography.headlineMedium, rollOnChange = true)
                Text(
                    stringResource(
                        R.string.feature_budgets_ui_of_amount,
                        amountText(p.totalBudget)
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = dims.spacing.xs),
                )
            }
            LimitProgressBar(
                fraction = (p.usedFraction ?: 0.0).toFloat(),
                modifier = Modifier.fillMaxWidth().height(dims.bar.thick),
                paceFraction = pace?.fraction,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (over) {
                        stringResource(
                            R.string.feature_budgets_ui_over,
                            amountText(p.remaining.abs())
                        )
                    } else {
                        stringResource(R.string.feature_budgets_ui_left, amountText(p.remaining))
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (over) SecuroTheme.extendedColors.expense else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (p.usedFraction != null) {
                    Text(
                        stringResource(
                            R.string.feature_budgets_ui_used,
                            formatPercent(p.usedFraction, locale)
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // The month's money as a daily allowance: a number to act on today, not only a total.
            pace?.perDay(p.remaining)?.let { perDay ->
                Text(
                    stringResource(R.string.feature_budgets_ui_per_day, amountText(perDay)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            ProjectedNote(showsPaceMark = pace != null)
            if (p.overCount > 0 || p.warningCount > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                    if (p.overCount > 0) {
                        StatusBadge(
                            pluralStringResource(
                                R.plurals.feature_budgets_ui_over_count,
                                p.overCount,
                                p.overCount
                            ), SecuroTheme.extendedColors.expense, size = BadgeSize.Large
                        )
                    }
                    if (p.warningCount > 0) {
                        StatusBadge(
                            pluralStringResource(
                                R.plurals.feature_budgets_ui_warning_count,
                                p.warningCount,
                                p.warningCount
                            ), SecuroTheme.extendedColors.warning, size = BadgeSize.Large
                        )
                    }
                }
            }
        }
    }
}

/**
 * What the spent amounts count: pending and projected transactions too. With [showsPaceMark],
 * it also says what the tick on the summary's bar means, as one note.
 */
@Composable
private fun ProjectedNote(modifier: Modifier = Modifier, showsPaceMark: Boolean = false) {
    val note = stringResource(R.string.feature_budgets_ui_includes_projected)
    Text(
        if (showsPaceMark) "$note\n${stringResource(R.string.feature_budgets_ui_pace_mark)}" else note,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** A row across every column of the grid (headings, the summary, messages). */
private val FullLine: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

/** Budget rows that shimmer while a month loads (per column on wide windows). */
private const val BUDGET_SKELETON_ROWS = 4
