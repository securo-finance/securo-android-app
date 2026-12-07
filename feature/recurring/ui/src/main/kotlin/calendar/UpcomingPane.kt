package com.usesecuro.feature.recurring.ui.calendar

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.feature.recurring.ui.amountLabel
import com.usesecuro.feature.recurring.ui.RULE_COLOR
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.MovingItem
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.calendar.MonthCalendar
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.calendar.MonthBar
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.ui.R
import com.usesecuro.feature.recurring.ui.RecurringUiState
import com.usesecuro.feature.recurring.ui.formatDate
import com.usesecuro.feature.recurring.ui.labelRes
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

/** What the calendar view asks for. */
internal class UpcomingActions(
    val onSelectMonth: (LocalDate) -> Unit = {},
    val onSelectDay: (LocalDate) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onOpenRule: (String) -> Unit = {},
)

/**
 * The calendar view: a month bar (a year back to a year ahead), the month's bills and income,
 * a calendar with a red underline on days with a bill and a green one on days with income, and the
 * occurrences below (the tapped day's, or the whole month's); each opens its rule.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpcomingPane(
    uiState: RecurringUiState,
    actions: UpcomingActions,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val upcoming = uiState.upcoming
    SecuroPullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = actions.onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
      BoxWithConstraints(Modifier.fillMaxSize()) {
        // Wide windows (a tablet in landscape): the month and its totals across the top, the calendar
        // on the left, the month's (or day's) occurrences as square-like cards on the right.
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            UpcomingWide(uiState, actions)
            return@BoxWithConstraints
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = dims.layout.fabClearance),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Like the Dashboard's calendar: arrows change the month, swipes belong to the tabs.
            item(key = UpcomingItem.MONTH.key) {
                MonthBar(
                    month = uiState.month,
                    firstMonth = uiState.firstMonth,
                    lastMonth = uiState.lastMonth,
                    homeMonth = uiState.thisMonth,
                    onSelectMonth = actions.onSelectMonth,
                    modifier = Modifier.contentWidth().padding(horizontal = dims.spacing.s),
                )
            }
            if (upcoming == null) {
                item(key = UpcomingItem.LOADING.key) { UpcomingPlaceholder() }
            } else {
                item(key = UpcomingItem.TOTALS.key) { MonthTotals(upcoming) }
                item(key = UpcomingItem.CALENDAR.key) {
                    MonthCalendar(
                        month = upcoming.month,
                        marks = upcoming.marks,
                        selectedDay = uiState.selectedDay,
                        onSelectDay = actions.onSelectDay,
                        expenseLabel = stringResource(R.string.feature_recurring_ui_bills),
                        incomeLabel = stringResource(R.string.feature_recurring_ui_income),
                        modifier = Modifier.contentWidth().padding(
                            horizontal = dims.spacing.l,
                            vertical = dims.spacing.s
                        ),
                    )
                }
                // Tapping a day swaps the rows below the calendar: the rows that stay glide, new ones
                // fade in (ListMotion), so the eye keeps its place instead of the list redrawing at once.
                item(key = UpcomingItem.LIST_HEADER.key) {
                    MovingItem {
                        ListHeader(
                            uiState.selectedDay,
                            actions.onSelectDay
                        )
                    }
                }
                if (upcoming.items.isEmpty()) {
                    item(key = UpcomingItem.EMPTY.key) {
                        Text(
                            stringResource(if (uiState.selectedDay == null) R.string.feature_recurring_ui_calendar_empty_month else R.string.feature_recurring_ui_calendar_empty_day),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = listItemMotion().contentWidth().padding(
                                horizontal = dims.spacing.l,
                                vertical = dims.spacing.xl
                            ),
                        )
                    }
                }
                // Income, then bills, each under its heading, like the Dashboard's calendar.
                val (income, bills) = upcoming.items.partition { it.rule.type == RecurringType.INCOME }
                listOf(
                    Triple(
                        UpcomingItem.INCOME_HEADER,
                        R.string.feature_recurring_ui_income,
                        income
                    ),
                    Triple(UpcomingItem.BILLS_HEADER, R.string.feature_recurring_ui_bills, bills),
                ).filter { it.third.isNotEmpty() }.forEach { (header, title, rows) ->
                    item(key = header.key) {
                        FlowHeader(
                            title,
                            rows.size,
                            income = header == UpcomingItem.INCOME_HEADER,
                            modifier = listItemMotion(),
                        )
                    }
                    items(rows, key = { "${it.rule.id}-${it.date}" }) { occurrence ->
                        OccurrenceRow(
                            occurrence,
                            onClick = { actions.onOpenRule(occurrence.rule.id) },
                            modifier = listItemMotion(),
                        )
                    }
                }
            }
        }
    }
      }
}

@Composable
internal fun MonthTotals(upcoming: UpcomingPresentation, fillWidth: Boolean = false) {
    val dims = MaterialTheme.dims
    SecuroCard(
        (if (fillWidth) Modifier.fillMaxWidth() else Modifier.contentWidth())
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_recurring_ui_calendar_month_total),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xl)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_recurring_ui_bills),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        upcoming.bills,
                        style = MaterialTheme.typography.titleLarge,
                        color = SecuroTheme.extendedColors.expense,
                        rollOnChange = true,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_recurring_ui_income),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        upcoming.income,
                        style = MaterialTheme.typography.titleLarge,
                        color = SecuroTheme.extendedColors.income,
                        rollOnChange = true,
                    )
                }
            }
            // The month's net: income left after the bills (Securo 0.21, #1553).
            val net = upcoming.income - upcoming.bills
            Column {
                Text(
                    stringResource(R.string.feature_recurring_ui_net),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MoneyText(
                    net,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (net.amount.signum() < 0) SecuroTheme.extendedColors.expense else SecuroTheme.extendedColors.income,
                    rollOnChange = true,
                )
            }
            if (upcoming.unconverted > 0) {
                Text(
                    pluralStringResource(
                        R.plurals.feature_recurring_ui_calendar_unconverted,
                        upcoming.unconverted,
                        upcoming.unconverted
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ListHeader(day: LocalDate?, onClearDay: (LocalDate) -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        Modifier.contentWidth()
            .padding(start = dims.spacing.l, end = dims.spacing.xs, top = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionHeading(
            day?.let { formatDate(it) }
                ?: stringResource(R.string.feature_recurring_ui_calendar_this_month),
            modifier = Modifier.weight(1f),
        )
        if (day != null) {
            IconButton(onClick = { onClearDay(day) }) {
                Icon(
                    Icons.Rounded.Close,
                    stringResource(R.string.feature_recurring_ui_calendar_whole_month)
                )
            }
        }
    }
}

/** "Income" or "Bills" over its rows, in its color, with how many there are. */
@Composable
internal fun FlowHeader(title: Int, count: Int, income: Boolean, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Row(
        modifier
            .contentWidth()
            .padding(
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
        // How many are due, as a number: they're scheduled items, not transactions yet.
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OccurrenceRow(occurrence: Occurrence, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val rule = occurrence.rule
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    Column(modifier.contentWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick)
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.sPlus),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            CategoryAvatar(
                icon = rule.categoryIcon,
                color = rule.categoryColor ?: RULE_COLOR
            )
            Column(Modifier.weight(1f)) {
                Text(
                    rule.description,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(
                        occurrence.date.toJavaLocalDate().format(formatter),
                        stringResource(rule.frequency.labelRes),
                        rule.accountName
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // In the rule's own currency, like the transaction it will create; signed like the
            // Transactions view's rows ("+$695.00", "−DOP582.00").
            Text(
                amountLabel(rule),
                style = MaterialTheme.typography.titleSmall,
                color = if (rule.type == RecurringType.INCOME) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
            )
        }
        HorizontalDivider(
            Modifier.padding(start = dims.layout.dividerInset),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun UpcomingPlaceholder() {
    val dims = MaterialTheme.dims
    ShimmerCards(
        Modifier.padding(dims.spacing.l),
        heights = listOf(dims.skeleton.header, dims.skeleton.calendar, dims.skeleton.row)
    )
}


/** The list's avatar color for a rule without a category (indigo, like the list view). */

/** The calendar view list's fixed rows, by key. */
private enum class UpcomingItem(val key: String) {
    MONTH("month"),
    LOADING("loading"),
    TOTALS("totals"),
    CALENDAR("calendar"),
    LIST_HEADER("list-header"),
    EMPTY("empty"),
    INCOME_HEADER("income-header"),
    BILLS_HEADER("bills-header"),
}
