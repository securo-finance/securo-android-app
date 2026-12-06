package com.usesecuro.feature.recurring.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.recurring.repositoryapi.PriceChange
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import java.math.BigDecimal
import com.usesecuro.feature.recurring.ui.calendar.buildUpcoming
import kotlinx.datetime.LocalDate

private val PreviewUsd = CurrencyCode("USD")

private val PreviewRent = RecurringTransaction(
    id = "rent",
    description = "Apartment rent",
    amount = Money(BigDecimal("1450.00"), PreviewUsd),
    amountInPrimaryCurrency = null,
    type = RecurringType.EXPENSE,
    frequency = RecurringFrequency.MONTHLY,
    weekendAdjustment = WeekendAdjustment.PREVIOUS_FRIDAY,
    dayOfMonth = 5,
    startDate = LocalDate(2025, 1, 5),
    endDate = null,
    accountId = "checking",
    accountName = "Checking",
    categoryId = "housing",
    categoryName = "Housing",
    categoryColor = "#6366F1",
    categoryIcon = "house",
    nextOccurrence = LocalDate(2026, 10, 5),
    isActive = true,
    autoGenerate = true,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val PreviewSalary = PreviewRent.copy(
    id = "salary",
    description = "Salary",
    amount = Money(BigDecimal("4200.00"), PreviewUsd),
    type = RecurringType.INCOME,
    frequency = RecurringFrequency.BIWEEKLY,
    weekendAdjustment = WeekendAdjustment.NONE,
    dayOfMonth = null,
    categoryId = "salary",
    categoryName = "Salary",
    categoryColor = "#10B981",
    categoryIcon = "briefcase",
    nextOccurrence = LocalDate(2026, 10, 10),
)

private val PreviewStreaming = PreviewRent.copy(
    id = "streaming",
    description = "Streaming subscription",
    amount = Money(BigDecimal("15.99"), PreviewUsd),
    weekendAdjustment = WeekendAdjustment.NONE,
    dayOfMonth = null,
    endDate = LocalDate(2027, 6, 30),
    accountName = "Credit card",
    categoryId = "entertainment",
    categoryName = "Entertainment",
    categoryColor = "#F59E0B",
    categoryIcon = "tv",
    nextOccurrence = LocalDate(2026, 10, 18),
    autoGenerate = false,
    syncState = SyncState.PENDING_UPDATE,
)

private val PreviewGym = PreviewRent.copy(
    id = "gym",
    description = "Gym membership",
    amount = Money(BigDecimal("49.00"), PreviewUsd),
    frequency = RecurringFrequency.MONTHLY,
    categoryId = "health",
    categoryName = "Health",
    categoryColor = "#EF4444",
    categoryIcon = "heart-pulse",
    nextOccurrence = null,
    isActive = false,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun RecurringScreenLoadedPreview() {
    SecuroTheme {
        RecurringScreen(
            uiState = RecurringUiState(
                presentation = RecurringPresentation(
                    active = listOf(PreviewRent, PreviewSalary, PreviewStreaming),
                    inactive = listOf(PreviewGym),
                    monthlyExpenses = Money(BigDecimal("1465.99"), PreviewUsd),
                    monthlyIncome = Money(BigDecimal("9100.00"), PreviewUsd),
                    priceChanges = listOf(
                        PriceChangeItem(
                            PreviewStreaming,
                            PriceChange(
                                previousDate = LocalDate(2026, 8, 18),
                                currentDate = LocalDate(2026, 9, 18),
                                previous = Money(BigDecimal("13.99"), PreviewUsd),
                                current = Money(BigDecimal("15.99"), PreviewUsd),
                                fraction = BigDecimal("0.143"),
                            ),
                        ),
                    ),
                ),
            ),
            onRefresh = {},
            onGenerate = {},
            onDiscard = {},
            onDismissMessage = {},
            onOpenEditor = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecurringScreenGeneratingPreview() {
    SecuroTheme {
        RecurringScreen(
            uiState = RecurringUiState(
                presentation = RecurringPresentation(
                    active = listOf(PreviewRent),
                    inactive = emptyList(),
                    monthlyExpenses = Money(BigDecimal("1450.00"), PreviewUsd),
                    monthlyIncome = Money(BigDecimal("0.00"), PreviewUsd),
                ),
                isGenerating = true,
            ),
            onRefresh = {},
            onGenerate = {},
            onDiscard = {},
            onDismissMessage = {},
            onOpenEditor = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecurringScreenEmptyPreview() {
    SecuroTheme {
        RecurringScreen(
            uiState = RecurringUiState(
                presentation = RecurringPresentation(
                    active = emptyList(),
                    inactive = emptyList(),
                    monthlyExpenses = Money(BigDecimal("0.00"), PreviewUsd),
                    monthlyIncome = Money(BigDecimal("0.00"), PreviewUsd),
                ),
            ),
            onRefresh = {},
            onGenerate = {},
            onDiscard = {},
            onDismissMessage = {},
            onOpenEditor = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecurringScreenLoadingPreview() {
    SecuroTheme {
        RecurringScreen(
            uiState = RecurringUiState(),
            onRefresh = {},
            onGenerate = {},
            onDiscard = {},
            onDismissMessage = {},
            onOpenEditor = {},
        )
    }
}

private val PreviewMonth = LocalDate(2026, 10, 1)

private val PreviewCalendarState =
    listOf(PreviewRent, PreviewSalary, PreviewStreaming, PreviewGym).let { rules ->
        RecurringUiState(
            presentation = RecurringPresentation(
                active = listOf(PreviewRent, PreviewSalary, PreviewStreaming),
                inactive = listOf(PreviewGym),
                monthlyExpenses = Money(BigDecimal("1465.99"), PreviewUsd),
                monthlyIncome = Money(BigDecimal("9100.00"), PreviewUsd),
            ),
            view = RecurringView.CALENDAR,
            month = PreviewMonth,
            firstMonth = LocalDate(2025, 10, 1),
            lastMonth = LocalDate(2027, 10, 1),
            upcoming = buildUpcoming(PreviewMonth, rules, emptySet(), PreviewUsd, day = null),
        )
    }

@PreviewLightDark
@Composable
private fun RecurringScreenCalendarPreview() {
    SecuroTheme {
        RecurringScreen(
            uiState = PreviewCalendarState,
            onRefresh = {},
            onGenerate = {},
            onDiscard = {},
            onDismissMessage = {},
            onOpenEditor = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecurringScreenCalendarDayPreview() {
    val day = LocalDate(2026, 10, 10)
    SecuroTheme {
        RecurringScreen(
            uiState = PreviewCalendarState.copy(
                selectedDay = day,
                upcoming = buildUpcoming(
                    PreviewMonth,
                    listOf(PreviewRent, PreviewSalary, PreviewStreaming),
                    emptySet(),
                    PreviewUsd,
                    day
                ),
            ),
            onRefresh = {},
            onGenerate = {},
            onDiscard = {},
            onDismissMessage = {},
            onOpenEditor = {},
            onBack = {},
        )
    }
}

/** Securo's summary of this month, with amounts it had no exchange rate for. */
@PreviewLightDark
@Composable
private fun SummaryCardThisMonthPreview() {
    SecuroTheme {
        SummaryCard(
            RecurringPresentation(
                active = listOf(PreviewRent, PreviewSalary),
                inactive = emptyList(),
                monthlyExpenses = Money(BigDecimal("531.65"), PreviewUsd),
                monthlyIncome = Money(BigDecimal("1470.72"), PreviewUsd),
                totalsBasis = TotalsBasis.THIS_MONTH,
                unconvertedCount = 2,
            ),
        )
    }
}
