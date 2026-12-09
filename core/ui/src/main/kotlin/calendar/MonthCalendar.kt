package com.usesecuro.core.ui.calendar

import com.usesecuro.core.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.datetime.toJavaLocalDate
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.theme.StepMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.usesecuro.core.common.unit.DAYS_PER_WEEK
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields

/** What one month's grid draws, kept together so a leaving month keeps its own marks. */
@Immutable
private data class ShownMonth(val month: LocalDate, val marks: Map<Int, DayMarks>, val selectedDay: LocalDate?)

/** Red (money out) and green (money in) underlines under a day. */
@Immutable
data class DayMarks(val expense: Boolean, val income: Boolean)

/**
 * A month as a calendar card: weeks start on the locale's first day, today is outlined, a tapped
 * day is filled, and each day can carry a red [DayMarks.expense] and a green [DayMarks.income]
 * underline, explained by a legend ([expenseLabel], [incomeLabel]).
 *
 * @param month any day of the month to show.
 * @param marks day of the month to its underlines.
 */
@Composable
fun MonthCalendar(
    month: LocalDate,
    marks: Map<Int, DayMarks>,
    selectedDay: LocalDate?,
    onSelectDay: (LocalDate) -> Unit,
    expenseLabel: String,
    incomeLabel: String,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val firstDayOfWeek = remember(locale) { WeekFields.of(locale).firstDayOfWeek.value }
    val weekdays = remember(locale, firstDayOfWeek) {
        (0 until DAYS_PER_WEEK).map {
            java.time.DayOfWeek.of((firstDayOfWeek - 1 + it) % DAYS_PER_WEEK + 1)
                .getDisplayName(TextStyle.NARROW_STANDALONE, locale)
        }
    }
    val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        // A thin outline sets the month apart from the cards around it.
        border = BorderStroke(dims.border.thin, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(Modifier.padding(dims.spacing.m)) {
            Row(Modifier.fillMaxWidth()) {
                weekdays.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(bottom = dims.spacing.xsPlus),
                    )
                }
            }
            // Another month steps in from the side time went (the weekdays and legend stay put);
            // the leaving grid keeps its own marks, so nothing of the new month shows on the old.
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            AnimatedContent(
                targetState = ShownMonth(month, marks, selectedDay),
                contentKey = { it.month },
                transitionSpec = { StepMotion.transition(forward = targetState.month > initialState.month, rtl = rtl) },
                label = "month",
            ) { shown ->
                Column {
                    remember(shown.month, firstDayOfWeek) { calendarWeeks(shown.month, firstDayOfWeek) }.forEach { week ->
                        Row(Modifier.fillMaxWidth()) {
                            week.forEach { day ->
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (day != null) {
                                        val date = LocalDate(shown.month.year, shown.month.month, day)
                                        DayCell(
                                            date = date,
                                            day = day,
                                            marks = shown.marks[day],
                                            isToday = date == today,
                                            isSelected = date == shown.selectedDay,
                                            labels = expenseLabel to incomeLabel,
                                            onClick = { onSelectDay(date) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.padding(top = dims.spacing.s),
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Legend(SecuroTheme.extendedColors.expense, expenseLabel)
                Legend(SecuroTheme.extendedColors.income, incomeLabel)
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    day: Int,
    marks: DayMarks?,
    isToday: Boolean,
    isSelected: Boolean,
    labels: Pair<String, String>,
    onClick: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val expense = SecuroTheme.extendedColors.expense
    val income = SecuroTheme.extendedColors.income
    val locale = LocalLocale.current.platformLocale
    val fullDate = remember(date, locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
            .format(date.toJavaLocalDate())
    }
    // Read as "Thursday, November 19, 2026, Today, Spent": a day number alone said nothing.
    val description = listOfNotNull(
        fullDate,
        stringResource(R.string.core_ui_calendar_today).takeIf { isToday },
        labels.first.takeIf { marks?.expense == true },
        labels.second.takeIf { marks?.income == true },
    ).joinToString(", ")
    val shape = RoundedCornerShape(dims.corner.mediumLarge)
    Column(
        Modifier
            .padding(dims.spacing.xxs)
            .fillMaxSize()
            .clip(shape)
            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .then(
                if (isToday && !isSelected) Modifier.border(
                    dims.border.thin,
                    MaterialTheme.colorScheme.primary,
                    shape
                ) else Modifier
            )
            .selectable(selected = isSelected, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            day.toString(),
            // The cell's description already says the date.
            modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (marks != null) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(dims.spacing.xxsPlus))
        // The underlines: red for money out, green for money in, side by side when both.
        Row(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xxs),
            modifier = Modifier.height(dims.component.calendarMarkHeight)
        ) {
            if (marks?.expense == true) Box(
                Modifier.width(if (marks.income) dims.component.calendarMarkHalf else dims.component.calendarMarkFull)
                    .fillMaxSize().clip(CircleShape).background(expense)
            )
            if (marks?.income == true) Box(
                Modifier.width(if (marks.expense) dims.component.calendarMarkHalf else dims.component.calendarMarkFull)
                    .fillMaxSize().clip(CircleShape).background(income)
            )
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    val dims = MaterialTheme.dims
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
    ) {
        Box(
            Modifier.size(
                width = dims.component.calendarMarkLegend,
                height = dims.component.calendarMarkHeight
            ).clip(CircleShape).background(color)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The month as weeks of 7 cells starting on [firstDayOfWeek] (ISO 1 = Monday … 7 = Sunday); `null`
 * cells pad the first and last weeks.
 */
fun calendarWeeks(month: LocalDate, firstDayOfWeek: Int): List<List<Int?>> {
    val first = LocalDate(month.year, month.month, 1)
    val length = java.time.YearMonth.of(month.year, month.month.ordinal + 1).lengthOfMonth()
    val lead = (first.dayOfWeek.ordinal + 1 - firstDayOfWeek + DAYS_PER_WEEK) % DAYS_PER_WEEK
    val cells = List(lead) { null } + (1..length).toList()
    return cells.chunked(DAYS_PER_WEEK)
        .map { week -> week + List(DAYS_PER_WEEK - week.size) { null } }
}
