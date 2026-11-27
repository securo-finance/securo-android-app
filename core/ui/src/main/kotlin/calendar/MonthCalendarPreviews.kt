package com.usesecuro.core.ui.calendar

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.foundation.layout.padding
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import kotlinx.datetime.LocalDate

@PreviewLightDark
@Composable
private fun MonthCalendarPreview() {
    SecuroTheme {
        Surface {
            MonthCalendar(
                month = LocalDate(2026, 10, 1),
                marks = mapOf(
                    3 to DayMarks(expense = true, income = false),
                    10 to DayMarks(expense = false, income = true),
                    15 to DayMarks(expense = true, income = true),
                    24 to DayMarks(expense = true, income = false),
                ),
                selectedDay = LocalDate(2026, 10, 15),
                onSelectDay = {},
                expenseLabel = "Spent",
                incomeLabel = "Income",
                modifier = Modifier.padding(MaterialTheme.dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun MonthBarPreview() {
    SecuroTheme {
        Surface {
            MonthBar(
                month = LocalDate(2026, 9, 1),
                firstMonth = LocalDate(2025, 10, 1),
                lastMonth = LocalDate(2027, 10, 1),
                homeMonth = LocalDate(2026, 10, 1),
                onSelectMonth = {},
            )
        }
    }
}
