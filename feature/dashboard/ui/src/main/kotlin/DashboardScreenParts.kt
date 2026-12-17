package com.usesecuro.feature.dashboard.ui

import com.usesecuro.core.designsystem.component.floatingNavBarClearance
import com.usesecuro.core.designsystem.component.emptyStateItem
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.core.designsystem.theme.contentWidth
import kotlinx.datetime.minus
import kotlinx.datetime.DatePeriod
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.time.UpdatedAgo
import com.usesecuro.core.ui.time.rememberUpdatedAgo
import com.usesecuro.core.ui.color.parseHexColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerColumns
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.budgets.repositoryapi.BudgetSummary
import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import java.time.Instant.ofEpochMilli
import java.time.ZoneId.systemDefault
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

@Composable
internal fun MonthContent(
    uiState: DashboardUiState,
    onRetry: () -> Unit,
    onOpenChart: (month: LocalDate, slice: Int?) -> Unit,
    shortcuts: HomeShortcutActions = HomeShortcutActions(),
    onPersonalize: (() -> Unit)? = null,
) {
    val recent = uiState.recent
    val dims = MaterialTheme.dims
    val presentation = uiState.presentation
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= dims.layout.twoColumnMinWidth
        if (wide && presentation == null && uiState.error == null) {
            // The two columns' shape while the month loads, not the phone's single column.
            DashboardColumnsPlaceholder(sidePadding = ((maxWidth - dims.layout.twoColumnMaxWidth) / 2).coerceAtLeast(dims.spacing.l))
        } else if (presentation != null && wide) {
            DashboardColumns(
                presentation,
                uiState.budgets,
                updateFailure = uiState.updateFailure,
                onOpenChart = { slice -> onOpenChart(presentation.month, slice) },
                showTrend = showsTrend(uiState.month, uiState.latestMonth),
                sidePadding = ((maxWidth - dims.layout.twoColumnMaxWidth) / 2).coerceAtLeast(dims.spacing.l),
                shortcuts = shortcuts,
                recent = recent,
                attention = uiState.attention,
                cards = uiState.cards,
                hidden = uiState.hiddenCards,
                onPersonalize = onPersonalize,
            )
        } else {
            val listState = rememberLazyListState()
            ScrollToTopOnReselect(listState)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(
                    start = dims.spacing.l,
                    top = dims.spacing.s,
                    end = dims.spacing.l,
                    bottom = dims.layout.fabClearanceCompact + floatingNavBarClearance()
                ),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    presentation != null -> dashboardItems(
                        presentation,
                        uiState.budgets,
                        updateFailure = uiState.updateFailure,
                        onOpenChart = { slice -> onOpenChart(presentation.month, slice) },
                        showTrend = showsTrend(uiState.month, uiState.latestMonth),
                        shortcuts = shortcuts,
                        recent = recent,
                        attention = uiState.attention,
                        cards = uiState.cards,
                        hidden = uiState.hiddenCards,
                        onPersonalize = onPersonalize,
                    )

                    uiState.error != null -> emptyStateItem(key = DashboardScreenPartsItem.ERROR.key) {
                        DashboardErrorState(
                            uiState.error,
                            onRetry
                        )
                    }

                    else -> item(key = DashboardScreenPartsItem.LOADING.key) {
                        HomeSkeleton()
                    }
                }
            }
        }
    }
}

/**
 * A month's cards on wide windows (tablets in landscape): two columns, each card under the
 * shorter one, in the phone's order; the "Updated" line spans both.
 */
@Composable
private fun DashboardColumns(
    p: DashboardPresentation,
    budgets: BudgetSummary?,
    updateFailure: DashboardError?,
    onOpenChart: (slice: Int?) -> Unit,
    showTrend: Boolean,
    sidePadding: Dp,
    shortcuts: HomeShortcutActions,
    recent: List<Transaction>,
    attention: HomeAttention,
    cards: HomeCards?,
    hidden: Set<DashBoardItemsKeys>,
    onPersonalize: (() -> Unit)?,
) {
    val dims = MaterialTheme.dims
    val gridState = rememberLazyStaggeredGridState()
    ScrollToTopOnReselect(gridState)
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        state = gridState,
        contentPadding = PaddingValues(
            start = sidePadding,
            top = dims.spacing.s,
            end = sidePadding,
            bottom = dims.layout.fabClearanceCompact + floatingNavBarClearance()
        ),
        verticalItemSpacing = dims.spacing.l,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        dashboardCards(p, budgets, showTrend = showTrend, hasRecent = recent.isNotEmpty(), attention = attention, hasCards = cards != null, hidden = hidden).forEach { card ->
            item(
                key = card.key,
                span = if (card == DashBoardItemsKeys.UPDATED) StaggeredGridItemSpan.FullLine else null,
            ) {
                DashboardCardFor(card, p, budgets, updateFailure, onOpenChart, shortcuts, recent, attention, cards)
            }
        }
        onPersonalize?.let { open ->
            item(key = PERSONALIZE_HOME_KEY, span = StaggeredGridItemSpan.FullLine) { PersonalizeHomeButton(open) }
        }
    }
}

/** A month's cards while pages slide, shimmering; cheap to draw (the sweep only redraws). */
@Composable
internal fun MonthPlaceholder() {
    val dims = MaterialTheme.dims
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            DashboardColumnsPlaceholder(sidePadding = ((maxWidth - dims.layout.twoColumnMaxWidth) / 2).coerceAtLeast(dims.spacing.l))
        } else {
            HomeSkeleton(
                Modifier.fillMaxSize()
                    .padding(start = dims.spacing.l, top = dims.spacing.s, end = dims.spacing.l)
            )
        }
    }
}

/** [DashboardColumns]' shape while a month loads: the summary and spending on the left, the rest on the right. */
@Composable
private fun DashboardColumnsPlaceholder(sidePadding: Dp) {
    val dims = MaterialTheme.dims
    val skeleton = dims.skeleton
    ShimmerColumns(
        listOf(listOf(skeleton.cardTall, skeleton.chartLarge), listOf(skeleton.cardCompact, skeleton.chartTall)),
        Modifier.fillMaxSize().padding(start = sidePadding, top = dims.spacing.s, end = sidePadding),
    )
}

internal fun LazyListScope.dashboardItems(
    p: DashboardPresentation,
    budgets: BudgetSummary?,
    onOpenChart: (slice: Int?) -> Unit,
    showTrend: Boolean = true,
    updateFailure: DashboardError? = null,
    shortcuts: HomeShortcutActions = HomeShortcutActions(),
    recent: List<Transaction> = emptyList(),
    attention: HomeAttention = HomeAttention(),
    cards: HomeCards? = null,
    hidden: Set<DashBoardItemsKeys> = emptySet(),
    onPersonalize: (() -> Unit)? = null,
) {
    dashboardCards(p, budgets, showTrend = showTrend, hasRecent = recent.isNotEmpty(), attention = attention, hasCards = cards != null, hidden = hidden).forEach { card ->
        item(key = card.key) { DashboardCardFor(card, p, budgets, updateFailure, onOpenChart, shortcuts, recent, attention, cards) }
    }
    onPersonalize?.let { open -> item(key = PERSONALIZE_HOME_KEY) { PersonalizeHomeButton(open) } }
}

/** One of the Stats view's [card]s, in a list or a column. */
@Composable
private fun DashboardCardFor(
    card: DashBoardItemsKeys,
    p: DashboardPresentation,
    budgets: BudgetSummary?,
    updateFailure: DashboardError?,
    onOpenChart: (slice: Int?) -> Unit,
    shortcuts: HomeShortcutActions,
    recent: List<Transaction>,
    attention: HomeAttention,
    cards: HomeCards?,
) {
    when (card) {
        DashBoardItemsKeys.UPDATED -> UpdatedLine(p.fetchedAtEpochMillis, updateFailure)
        DashBoardItemsKeys.SUMMARY -> SummaryCard(
            p.summary,
            income = p.income,
            expenses = p.expenses,
            incomeChange = p.incomeChange,
            expensesChange = p.expensesChange,
            monthInProgress = p.monthInProgress,
        )

        DashBoardItemsKeys.BALANCE_FLOW -> p.balanceFlow?.let { BalanceFlowCard(it) }
        DashBoardItemsKeys.SHORTCUTS -> HomeShortcuts(shortcuts)

        // The count is of every month (Securo's), so the row opens that same list, not this
        // month's chart slice: the number promised is the number found.
        DashBoardItemsKeys.ATTENTION -> NeedsAttentionCard(
            attention = attention,
            onOpenConnections = shortcuts.onOpenConnections,
            uncategorizedCount = p.uncategorizedCount,
            uncategorizedAmount = p.uncategorizedAmount,
            onOpenFlagged = shortcuts.onOpenFlagged,
            onOpenUncategorized = shortcuts.onOpenUncategorized,
        )

        DashBoardItemsKeys.CATEGORIES -> SpendingCard(p, onOpenChart = onOpenChart)
        DashBoardItemsKeys.BUDGETS -> budgets?.let { BudgetsCard(it) }
        DashBoardItemsKeys.CARDS -> cards?.let {
            CreditCardsCard(it, onOpenCard = shortcuts.onOpenAccount, onViewAll = shortcuts.onViewAllAccounts)
        }
        DashBoardItemsKeys.TREND -> TrendCard(p)
        DashBoardItemsKeys.RECENT -> RecentTransactionsCard(
            recent,
            onOpen = shortcuts.onOpenTransaction,
            onViewAll = { shortcuts.onViewAllTransactions(p.month) },
        )

        DashBoardItemsKeys.UPCOMING -> UpcomingCard(p, onViewAll = shortcuts.onViewAllUpcoming)
    }
}

/**
 * The Stats view's cards, in order: under the "Updated" line, the summary leads, with how the
 * balance moved against past months under it ([DashboardPresentation.balanceFlow]; left out before
 * the month has a balance), then what needs
 * attention (Expense, Income and Transfer are in the FAB menu, not a row of cards) ([attention] and the month's
 * transactions without a category; left out when there are none), spending by category with the
 * month's latest transactions ([hasRecent]) right under it (what was spent, then on what), and
 * income and expenses; the others show only when they have something to say. The credit cards'
 * debt ([hasCards]) follows the budgets: both are about what's left to spend. Cards the person
 * turned off in "Personalize Home" ([hidden]) are left out; the order stays the same.
 */
internal fun dashboardCards(
    p: DashboardPresentation,
    budgets: BudgetSummary?,
    showTrend: Boolean = true,
    hasRecent: Boolean = false,
    attention: HomeAttention = HomeAttention(),
    hasCards: Boolean = false,
    hidden: Set<DashBoardItemsKeys> = emptySet(),
): List<DashBoardItemsKeys> = buildList {
    add(DashBoardItemsKeys.UPDATED)
    add(DashBoardItemsKeys.SUMMARY)
    if (p.balanceFlow != null) add(DashBoardItemsKeys.BALANCE_FLOW)
    if (p.uncategorizedCount > 0 || !attention.isEmpty) add(DashBoardItemsKeys.ATTENTION)
    add(DashBoardItemsKeys.CATEGORIES)
    if (hasRecent) add(DashBoardItemsKeys.RECENT)
    if (budgets != null) add(DashBoardItemsKeys.BUDGETS)
    if (hasCards) add(DashBoardItemsKeys.CARDS)
    if (showTrend && p.trend.isNotEmpty()) add(DashBoardItemsKeys.TREND)
    if (p.upcoming.isNotEmpty()) add(DashBoardItemsKeys.UPCOMING)
}.filterNot { it in hidden }

enum class DashBoardItemsKeys(val key: String) {
    UPDATED("updated"),
    SUMMARY("summary"),
    BALANCE_FLOW("balance-flow"),
    SHORTCUTS("shortcuts"),
    ATTENTION("attention"),
    CATEGORIES("categories"),
    BUDGETS("budgets"),
    CARDS("credit-cards"),
    TREND("trend"),
    RECENT("transactions"),
    UPCOMING("upcoming"),
    ;

    companion object {
        /**
         * The cards "Personalize Home" can turn off, in Home's order. The "Updated" line and the
         * summary always show (they are what Home answers), and so does "Needs attention", which
         * shows only when something needs a person and must not be silenced by an old choice.
         */
        val optional: List<DashBoardItemsKeys> = listOf(BALANCE_FLOW, CATEGORIES, RECENT, BUDGETS, CARDS, TREND, UPCOMING)
    }
}

/** The stored keys of the cards turned off, as cards; keys of cards that no longer exist are ignored. */
internal fun hiddenHomeCards(keys: Set<String>): Set<DashBoardItemsKeys> =
    DashBoardItemsKeys.optional.filterTo(mutableSetOf()) { it.key in keys }

/**
 * When the copy shown was downloaded, counting up while the screen stays open. After a failed
 * refresh ([updateFailure]) the reason leads, in the error color: the figures may be out of date.
 * Not when the server can't be reached: the banner above every screen already says so.
 */
@Composable
internal fun UpdatedLine(fetchedAt: Long, updateFailure: DashboardError? = null) {
    val text = when (val ago = rememberUpdatedAgo(fetchedAt)) {
        UpdatedAgo.JustNow -> stringResource(R.string.feature_dashboard_ui_updated_now)
        is UpdatedAgo.Minutes -> pluralStringResource(
            R.plurals.feature_dashboard_ui_updated_minutes,
            ago.minutes,
            ago.minutes
        )

        UpdatedAgo.At -> stringResource(
            R.string.feature_dashboard_ui_updated_at,
            ofEpochMilli(fetchedAt).atZone(systemDefault())
                .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)),
        )
    }
    Column(Modifier.contentWidth()) {
        if (updateFailure != null && updateFailure != DashboardError.OFFLINE) {
            Text(
                stringResource(updateFailure.messageRes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun UpcomingCard(p: DashboardPresentation, onViewAll: () -> Unit = {}) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    DashboardCard(title = R.string.feature_dashboard_ui_upcoming, action = { ViewAllButton(onViewAll) }) {
        p.upcomingTotals?.let { UpcomingTotalsRow(it) }
        p.upcoming.forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                Text(
                    item.date.toJavaLocalDate().format(dateFormat),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = dims.layout.minTouchTarget),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        item.description,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    item.categoryName?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Signed like every list's amounts ("+", "−").
                Text(
                    signedAmount(item.amount, if (item.isIncome) AmountSign.IN else AmountSign.OUT),
                    style = MaterialTheme.typography.bodyMedium,
                    // Bills in the expense color, like every other list (they showed in white).
                    color = if (item.isIncome) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
                )
            }
        }
    }
}

@Composable
internal fun DashboardErrorState(error: DashboardError, onRetry: () -> Unit) {
    val dims = MaterialTheme.dims
    ErrorState(
        message = stringResource(error.messageRes),
        onRetry = onRetry,
        modifier = Modifier.contentWidth().padding(top = dims.spacing.huge)
    )
}

/**
 * A Dashboard card; with [onExpand], tapping it (outside its chart) opens the chart full screen.
 * [action] sits at the end of the title row (a list's "View all").
 */
@Composable
internal fun DashboardCard(
    title: Int? = null,
    onExpand: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val dims = MaterialTheme.dims
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    if (action != null) Box(Modifier.withoutHeight()) { action() }
                    if (onExpand != null) {
                        Icon(
                            Icons.Rounded.OpenInFull,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(dims.icon.medium),
                        )
                    }
                }
            }
            content()
        }
    }
    if (onExpand == null) {
        Card(Modifier.contentWidth(), colors = colors, content = body)
    } else {
        val label = stringResource(R.string.feature_dashboard_ui_open_full_screen)
        Card(
            onClick = onExpand,
            modifier = Modifier.contentWidth().semantics { onClick(label = label, action = null) },
            colors = colors,
            content = body
        )
    }
}

/**
 * Lays the content out at its full size, centered on its slot, but takes no height in its row.
 * A title row's action ("View all", a 48 dp touch target) then doesn't make that row taller than
 * the title: every card's title sits at the same distance from the card's top and from its
 * content, with or without an action. The action still draws and takes taps at its full size,
 * over the card's padding above and the gap below the row.
 */
internal fun Modifier.withoutHeight(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0))
    layout(placeable.width, 0) { placeable.place(0, -placeable.height / 2) }
}

@Composable
internal fun Label(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun LegendItem(color: Color, label: Int) = LegendItem(color, stringResource(label))

@Composable
internal fun LegendItem(color: Color, label: String) {
    val dims = MaterialTheme.dims
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
    ) {
        Dot(color)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun Dot(color: Color) {
    val dims = MaterialTheme.dims
    Spacer(
        Modifier
            .size(dims.chart.legendDot)
            .background(color, CircleShape)
    )
}

internal val DashboardError.messageRes: Int
    get() = when (this) {
        DashboardError.OFFLINE -> R.string.feature_dashboard_ui_error_offline
        DashboardError.UNTRUSTED_CERTIFICATE -> R.string.feature_dashboard_ui_error_certificate
        DashboardError.SERVER_ERROR -> R.string.feature_dashboard_ui_error_server
    }

/** `#RRGGBB` from Securo categories. */
internal fun parseColor(hex: String?): Color? = parseHexColor(hex)

/**
 * "Income and expenses, last 6 months" belongs to the recent months: it shows for [month] only when
 * that month is within the last [TREND_MONTHS] up to [latestMonth].
 */
internal fun showsTrend(month: LocalDate, latestMonth: LocalDate): Boolean =
    month >= latestMonth.minus(DatePeriod(months = TREND_MONTHS - 1))

/** The months the trend card covers. */
private const val TREND_MONTHS = 6

/** This file's fixed list rows, by key. */
private enum class DashboardScreenPartsItem(val key: String) {
    ERROR("error"),
    LOADING("loading"),
}
