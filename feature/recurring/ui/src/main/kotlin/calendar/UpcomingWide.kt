package com.usesecuro.feature.recurring.ui.calendar

import com.usesecuro.core.designsystem.component.ShimmerTiles
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import com.usesecuro.core.designsystem.theme.MovingCell
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.component.edgeToEdgeItem
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.calendar.MonthBar
import com.usesecuro.core.ui.calendar.MonthCalendar
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.ui.R
import com.usesecuro.feature.recurring.ui.RULE_COLOR
import com.usesecuro.feature.recurring.ui.RecurringUiState
import com.usesecuro.feature.recurring.ui.amountLabel
import com.usesecuro.feature.recurring.ui.labelRes
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

/**
 * The calendar view on wide windows: the month bar and the month's totals across the top, then the
 * calendar on the left and, beside it, "This month" (or the tapped day) with its income and bills
 * as square-like cards, each opening its rule.
 */
@Composable
internal fun UpcomingWide(uiState: RecurringUiState, actions: UpcomingActions) {
    val dims = MaterialTheme.dims
    val upcoming = uiState.upcoming
    val side = dims.spacing.l
    Row(Modifier.fillMaxSize()) {
        // The month, its totals and the calendar on the left, scrolling together.
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                .padding(top = dims.spacing.s, bottom = dims.layout.fabClearance),
        ) {
            MonthBar(
                month = uiState.month,
                firstMonth = uiState.firstMonth,
                lastMonth = uiState.lastMonth,
                homeMonth = uiState.thisMonth,
                onSelectMonth = actions.onSelectMonth,
                modifier = Modifier.fillMaxWidth().padding(horizontal = dims.spacing.s),
            )
            if (upcoming == null) {
                ShimmerCards(Modifier.padding(side), heights = listOf(dims.skeleton.summary, dims.skeleton.calendar))
            } else {
                MonthTotals(upcoming, fillWidth = true)
                MonthCalendar(
                    month = upcoming.month,
                    marks = upcoming.marks,
                    selectedDay = uiState.selectedDay,
                    onSelectDay = actions.onSelectDay,
                    expenseLabel = stringResource(R.string.feature_recurring_ui_bills),
                    incomeLabel = stringResource(R.string.feature_recurring_ui_income),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = side, vertical = dims.spacing.s),
                )
            }
        }
        // "This month" (or the tapped day) on the right, the whole height.
        if (upcoming == null) {
            ShimmerTiles(Modifier.weight(1f).padding(top = dims.spacing.s, end = side), sections = 2, rows = 1)
            return@Row
        }
            val (income, bills) = upcoming.items.partition { it.rule.type == RecurringType.INCOME }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(dims.layout.tileMinWidth),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(end = side, bottom = dims.layout.fabClearance),
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                // The headings pad themselves like the list's: drawn over the grid's side padding, they line
                // up with the cards.
                edgeToEdgeItem("list-header", side, moving = true) { ListHeader(uiState.selectedDay, actions.onSelectDay) }
                if (upcoming.items.isEmpty()) {
                    edgeToEdgeItem("empty", side, moving = true) {
                        Text(
                            stringResource(
                                if (uiState.selectedDay == null) {
                                    R.string.feature_recurring_ui_calendar_empty_month
                                } else {
                                    R.string.feature_recurring_ui_calendar_empty_day
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = side, vertical = dims.spacing.xl),
                        )
                    }
                }
                // Income, then bills, each under its heading, like the list below the calendar.
                listOf(
                    Triple("income", R.string.feature_recurring_ui_income, income),
                    Triple("bills", R.string.feature_recurring_ui_bills, bills),
                ).filter { it.third.isNotEmpty() }.forEach { (key, title, rows) ->
                    edgeToEdgeItem("$key-header", side, moving = true) { FlowHeader(title, rows.size, income = key == "income") }
                    items(rows, key = { "${it.rule.id}-${it.date}" }) { occurrence ->
                        MovingCell { OccurrenceTile(occurrence, onClick = { actions.onOpenRule(occurrence.rule.id) }) }
                    }
                }
            }
    }
}

/** One coming occurrence as a square-like card: its category, what and when, how often and where, and the amount. */
@Composable
private fun OccurrenceTile(occurrence: Occurrence, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    val rule = occurrence.rule
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    TileCard {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare()
                .clickable(onClick = onClick)
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            CategoryAvatar(icon = rule.categoryIcon, color = rule.categoryColor ?: RULE_COLOR)
            Spacer(Modifier.size(dims.spacing.xs))
            Text(rule.description, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                occurrence.date.toJavaLocalDate().format(formatter),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                listOfNotNull(stringResource(rule.frequency.labelRes), rule.accountName).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // The amount sits at the bottom, however much text there is above it.
            Spacer(Modifier.weight(1f))
            // In the rule's own currency, like the transaction it will create.
            Text(
                amountLabel(rule),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (rule.type == RecurringType.INCOME) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
                maxLines = 1,
            )
        }
    }
}
