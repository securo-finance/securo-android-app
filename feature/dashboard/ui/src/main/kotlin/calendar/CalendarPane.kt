package com.usesecuro.feature.dashboard.ui.calendar

import com.usesecuro.core.ui.sheet.SheetChipGroup
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.sheet.SheetChoice
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.rounded.Tune
import com.usesecuro.core.ui.layout.SectionHeading
import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.component.filterRowArrangement
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import com.usesecuro.core.ui.chip.SecuroFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.MovingItem
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.calendar.MonthBar
import com.usesecuro.core.ui.calendar.MonthCalendar
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.dashboard.ui.DashboardTransactionRow
import com.usesecuro.feature.dashboard.ui.R
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.usesecuro.core.ui.sheet.SheetTitle

internal class CalendarActions(
    val onOpenCategories: () -> Unit = {},
    val onCloseCategories: () -> Unit = {},
    val onSelectCategory: (String?) -> Unit = {},
    val onSelectFlow: (CalendarFlow) -> Unit = {},
    val onSelectDay: (LocalDate) -> Unit = {},
    val onRefresh: () -> Unit = {},
    /** Another month (the arrows), or back to the latest one (a tap on the month's name). */
    val onSelectMonth: (LocalDate) -> Unit = {},
    val onOpenTransaction: (String) -> Unit = {},
    /** A long press, or a tap while selecting: selects or unselects the row (`null` for viewers). */
    val onToggleSelection: ((Transaction) -> Unit)? = null,
)

/**
 * The month as a calendar: red under days you spent, green under days you earned, and the list
 * below; on wide windows (a tablet in landscape) the list sits beside the calendar instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarPane(
    uiState: CalendarUiState,
    actions: CalendarActions,
    month: LocalDate,
    latestMonth: LocalDate,
    modifier: Modifier = Modifier,
    selected: Set<String> = emptySet(),
) {
    val dims = MaterialTheme.dims
    // Room for the Add / Ask buttons and the floating bar.
    val bottom = dims.layout.calendarClearance + dims.layout.floatingNavBarClearance
    SecuroPullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = actions.onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= dims.layout.twoColumnMinWidth) {
                Row(Modifier.fillMaxSize()) {
                    // The filters start lower than the list beside them's header: right under the tabs, they
                    // looked stuck to them.
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(top = dims.spacing.l, bottom = bottom),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        calendarItems(uiState, actions, month, latestMonth, wide = true)
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(top = dims.spacing.s, bottom = bottom),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        dayListItems(uiState, actions, selected, wide = true)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottom),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    calendarItems(uiState, actions, month, latestMonth)
                    dayListItems(uiState, actions, selected)
                }
            }
        }
    }
}

/** The filters, the month's arrows and the calendar (a skeleton while it loads). */
private fun LazyListScope.calendarItems(
    uiState: CalendarUiState,
    actions: CalendarActions,
    month: LocalDate,
    latestMonth: LocalDate,
    wide: Boolean = false,
) {
    item(key = CalendarItem.FILTERS.key) {
        Filters(
            uiState,
            onCategory = actions.onOpenCategories,
            onFlow = actions.onSelectFlow
        )
    }
    // Arrows change the month, so horizontal swipes stay with the [Dashboard | Calendar] pager.
    item(key = CalendarItem.MONTH.key) {
        val dims = MaterialTheme.dims
        MonthBar(
            month = month,
            firstMonth = latestMonth.minus(DatePeriod(months = CALENDAR_MONTHS_BACK)),
            lastMonth = latestMonth,
            homeMonth = latestMonth,
            onSelectMonth = actions.onSelectMonth,
            // Close under the filters (a gap opened there), the calendar's room below.
            modifier = Modifier.contentWidth().padding(
                start = dims.spacing.s,
                end = dims.spacing.s,
                bottom = dims.spacing.m
            ),
        )
    }
    val presentation = uiState.presentation
    if (presentation == null) {
        item(key = CalendarItem.LOADING.key) {
            val dims = MaterialTheme.dims
            // On wide windows the day's transactions load beside the calendar, not under it.
            ShimmerCards(
                Modifier.padding(dims.spacing.l),
                heights = if (wide) {
                    listOf(dims.skeleton.calendar)
                } else {
                    listOf(dims.skeleton.calendar, dims.skeleton.row, dims.skeleton.row)
                },
            )
        }
    } else {
        item(key = CalendarItem.CALENDAR.key) {
            CalendarCard(
                presentation,
                uiState.filters.day,
                actions.onSelectDay
            )
        }
    }
}

/** The month's (or the picked day's) transactions under their heading; nothing while loading. */
private fun LazyListScope.dayListItems(
    uiState: CalendarUiState,
    actions: CalendarActions,
    selected: Set<String>,
    wide: Boolean = false,
) {
    val presentation = uiState.presentation ?: run {
        // Beside the calendar, the list's place shimmers too.
        if (wide) item(key = CalendarItem.LIST_LOADING.key) { ShimmerList(rows = CALENDAR_LIST_ROWS) }
        return
    }
    // Tapping a day swaps the rows below the calendar: the rows that stay glide, new ones fade in
    // (ListMotion), so the eye keeps its place instead of the whole list redrawing in one frame.
    item(key = CalendarItem.LIST_HEADER.key) {
        MovingItem {
            ListHeader(
                uiState.filters.day,
                presentation.items.size
            ) { day -> actions.onSelectDay(day) }
        }
    }
    if (presentation.items.isEmpty()) {
        item(key = CalendarItem.EMPTY.key) {
            val dims = MaterialTheme.dims
            Text(
                stringResource(R.string.feature_dashboard_ui_calendar_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = listItemMotion().contentWidth().padding(
                    horizontal = dims.spacing.l,
                    vertical = dims.spacing.xl
                ),
            )
        }
    }
    // Money in, then money out, each under its heading (no + or - to tell them apart).
    val (income, expenses) = presentation.items.partition { it.type == TransactionType.CREDIT }
    listOf(
        Triple(CalendarItem.INCOME_HEADER, R.string.feature_dashboard_ui_income, income),
        Triple(CalendarItem.EXPENSES_HEADER, R.string.feature_dashboard_ui_expenses, expenses),
    ).filter { it.third.isNotEmpty() }.forEach { (header, title, rows) ->
        item(key = header.key) {
            SectionHeader(
                title,
                rows.size,
                income = header == CalendarItem.INCOME_HEADER,
                modifier = listItemMotion(),
            )
        }
        items(rows, key = { it.id }) { transaction ->
            val category = transaction.categoryId?.let(uiState.categoriesById::get)
            val toggle = actions.onToggleSelection?.takeIf { !transaction.isShared }
            DashboardTransactionRow(
                transaction,
                onClick = {
                    when {
                        selected.isEmpty() -> actions.onOpenTransaction(transaction.id)
                        toggle != null -> toggle(transaction)
                    }
                },
                icon = category?.icon,
                color = category?.color,
                selected = transaction.id in selected,
                onLongClick = toggle?.let { { it(transaction) } },
                // The transaction's form grows out of its row (not while selecting).
                modifier = listItemMotion()
                    .then(containerTransformSource(ContainerTransform.transaction(transaction.id), enabled = selected.isEmpty())),
            )
        }
    }
    if (presentation.hidesTransfers) {
        item(key = CalendarItem.TRANSFERS_NOTE.key) {
            val dims = MaterialTheme.dims
            Text(
                stringResource(R.string.feature_dashboard_ui_calendar_transfers_hidden),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = listItemMotion().contentWidth()
                    .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
            )
        }
    }
}

/** "Income" or "Expenses" over its rows, in its color, with how many there are. */
@Composable
private fun SectionHeader(title: Int, count: Int, income: Boolean, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Row(
        modifier.contentWidth().padding(
            start = dims.spacing.l,
            end = dims.spacing.l,
            top = dims.spacing.m,
            bottom = dims.spacing.xs
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.labelLarge,
            color = if (income) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        Text(
            pluralStringResource(R.plurals.feature_dashboard_ui_calendar_count, count, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Filters(
    uiState: CalendarUiState,
    onCategory: () -> Unit,
    onFlow: (CalendarFlow) -> Unit
) {
    val dims = MaterialTheme.dims
    val category = uiState.filters.categoryId?.let(uiState.categoriesById::get)
    FlowRow(
        modifier = Modifier.contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.xs),

        horizontalArrangement = filterRowArrangement(dims.spacing.s),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.xs),
    ) {
        // First, like the Transactions view's: the type behind a filter chip, then the category.
        var typeOpen by rememberSaveable { mutableStateOf(false) }
        val filtersLabel = stringResource(R.string.feature_dashboard_ui_calendar_filters)
        FilterChip(
            selected = uiState.filters.flow != null,
            onClick = { typeOpen = true },
            label = {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.medium)
                )
            },
            modifier = Modifier.semantics { contentDescription = filtersLabel },
        )
        FilterChip(
            selected = category != null,
            onClick = onCategory,
            label = {
                Text(
                    category?.name
                        ?: stringResource(R.string.feature_dashboard_ui_calendar_all_categories),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = category?.let {
                {
                    CategoryAvatar(
                        it.icon,
                        it.color,
                        size = dims.icon.medium
                    )
                }
            },
            trailingIcon = {
                Icon(
                    Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.medium)
                )
            },
        )
        if (typeOpen) {
            FlowSheet(
                selected = uiState.filters.flow,
                onFlow = onFlow,
                onDismiss = { typeOpen = false },
            )
        }
    }
}

/** The calendar's filter sheet: the type (all, income, expenses) as chips that apply at once. */
@Composable
private fun FlowSheet(
    selected: CalendarFlow?,
    onFlow: (CalendarFlow) -> Unit,
    onDismiss: () -> Unit,
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.feature_dashboard_ui_calendar_filters))
        SheetBody {
            SheetChipGroup(stringResource(R.string.feature_dashboard_ui_calendar_type)) {
                // "All types" clears the type: selecting the chosen one again turns it off.
                SecuroFilterChip(
                    selected = selected == null,
                    onClick = { selected?.let(onFlow) },
                    label = stringResource(R.string.feature_dashboard_ui_calendar_all_types),
                )
                CalendarFlow.entries.forEach { flow ->
                    SecuroFilterChip(
                        selected = selected == flow,
                        onClick = { if (selected != flow) onFlow(flow) },
                        label = stringResource(
                            when (flow) {
                                CalendarFlow.INCOME -> R.string.feature_dashboard_ui_income
                                CalendarFlow.EXPENSES -> R.string.feature_dashboard_ui_expenses
                            },
                        ),
                    )
                }
            }
        }
    }
}

/**
 * "‹ October 2026 ›": the arrows go a month back or forward (not past [latestMonth], nor more
 * than [CALENDAR_MONTHS_BACK] back); tapping the name returns to [latestMonth].
 */
/** As far back as the Dashboard's month strip goes (ten years). */
private const val CALENDAR_MONTHS_BACK = 119

@Composable
private fun CalendarCard(
    presentation: CalendarPresentation,
    selectedDay: LocalDate?,
    onSelectDay: (LocalDate) -> Unit
) {
    val dims = MaterialTheme.dims
    MonthCalendar(
        month = presentation.month,
        marks = presentation.marks,
        selectedDay = selectedDay,
        onSelectDay = onSelectDay,
        expenseLabel = stringResource(R.string.feature_dashboard_ui_calendar_legend_expense),
        incomeLabel = stringResource(R.string.feature_dashboard_ui_calendar_legend_income),
        modifier = Modifier.contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
    )
}

@Composable
private fun ListHeader(day: LocalDate?, count: Int, onClearDay: (LocalDate) -> Unit) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    Row(
        Modifier.contentWidth()
            // Less at the end when the clear button is there (it has its own padding).
            .padding(
                start = dims.spacing.l,
                end = if (day != null) dims.spacing.xs else dims.spacing.l,
                top = dims.spacing.m
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionHeading(
            day?.toJavaLocalDate()?.format(formatter)
                ?: stringResource(R.string.feature_dashboard_ui_calendar_transactions),
            modifier = Modifier.weight(1f),
        )
        Text(
            pluralStringResource(R.plurals.feature_dashboard_ui_calendar_count, count, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (day != null) {
            IconButton(onClick = { onClearDay(day) }) {
                Icon(
                    Icons.Rounded.Close,
                    stringResource(R.string.feature_dashboard_ui_calendar_whole_month)
                )
            }
        }
    }
}

/** "All categories" and the spending categories, like the transactions filters; the Dashboard draws it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategorySheet(
    uiState: CalendarUiState,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    // Opens at full height, like the fee percentages: with a half-height stop, Material 3 (1.5 alpha)
    // stopped taking taps once the sheet was dragged open.
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(stringResource(R.string.feature_dashboard_ui_calendar_category))
        LazyColumn(
            modifier = Modifier.selectableGroup(),
            contentPadding = PaddingValues(bottom = dims.spacing.l)
        ) {
            item(key = CalendarItem.ALL.key) {
                CategoryOptionRow(
                    null,
                    null,
                    stringResource(R.string.feature_dashboard_ui_calendar_all_categories),
                    uiState.filters.categoryId == null
                ) { onSelect(null) }
            }
            items(uiState.categories, key = { it.id }) { category ->
                CategoryOptionRow(
                    category.icon,
                    category.color,
                    category.name,
                    uiState.filters.categoryId == category.id
                ) { onSelect(category.id) }
            }
        }
    }
}

@Composable
private fun CategoryOptionRow(
    icon: String?,
    color: String?,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val dims = MaterialTheme.dims
    SheetChoice(
        label,
        selected = selected,
        onClick = onClick,
        leading = color?.let { { CategoryAvatar(icon, it, size = dims.avatar.extraSmall) } },
    )
}

@Suppress("unused")
private val Zero = BigDecimal.ZERO

/** The calendar list's fixed rows, and the category sheet's "All" row, by key. */
private enum class CalendarItem(val key: String) {
    FILTERS("filters"),
    MONTH("month"),
    LOADING("loading"),
    LIST_LOADING("list-loading"),
    CALENDAR("calendar"),
    LIST_HEADER("list-header"),
    EMPTY("empty"),
    ALL("all"),
    INCOME_HEADER("income-header"),
    EXPENSES_HEADER("expenses-header"),
    TRANSFERS_NOTE("transfers-note"),
}

/** Rows that shimmer beside the calendar while a month loads. */
private const val CALENDAR_LIST_ROWS = 5
