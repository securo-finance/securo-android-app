package com.usesecuro.core.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.theme.StepMotion
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.month.formatMonthYear

/**
 * "‹ October 2026 ›": a calendar's month, changed one at a time with the arrows between
 * [firstMonth] and [lastMonth]; tapping the name goes back to [homeMonth] (the latest, or this month).
 * For calendars that leave horizontal swipes to their screen's tabs (the Dashboard's, Recurring's).
 */
@Composable
fun MonthBar(
    month: LocalDate,
    firstMonth: LocalDate,
    lastMonth: LocalDate,
    homeMonth: LocalDate,
    onSelectMonth: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    // Room above, so the bar doesn't sit against the tabs or the filter chips.
    Row(
        modifier.padding(top = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onSelectMonth(month.minus(DatePeriod(months = 1))) },
            enabled = month > firstMonth
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.core_ui_calendar_previous_month)
            )
        }
        TextButton(
            onClick = { onSelectMonth(homeMonth) },
            enabled = month != homeMonth,
            modifier = Modifier.weight(1f)
        ) {
            // The name steps the same way as the calendar under it.
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            AnimatedContent(
                targetState = month,
                transitionSpec = { StepMotion.transition(forward = targetState > initialState, rtl = rtl) },
                label = "monthName",
            ) { shown ->
                Text(
                    formatMonthYear(shown, locale),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        IconButton(
            onClick = { onSelectMonth(month.plus(DatePeriod(months = 1))) },
            enabled = month < lastMonth
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.core_ui_calendar_next_month)
            )
        }
    }
}
