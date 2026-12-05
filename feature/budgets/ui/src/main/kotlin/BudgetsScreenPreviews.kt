package com.usesecuro.feature.budgets.ui

import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.budgets.repositoryapi.Budget
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.repositoryapi.BudgetSyncError
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewCurrency = CurrencyCode("USD")
private val PreviewMonth = LocalDate(2026, 9, 1)

/** The 18th of September's 30 days, for the pace mark. */
private const val PREVIEW_DAY = 18
private const val PREVIEW_DAYS = 30
private val PreviewZero = Money(BigDecimal("0.00"), PreviewCurrency)

private val PreviewBudgetLines = listOf(
    BudgetLine(
        categoryId = "groceries",
        categoryName = "Groceries",
        categoryColor = "#22C55E",
        categoryIcon = "shopping-cart",
        groupName = "Essentials",
        budget = Budget(
            id = "b1",
            categoryId = "groceries",
            amount = Money(BigDecimal("600.00"), PreviewCurrency),
            month = PreviewMonth,
            isRecurring = true,
            syncState = SyncState.SYNCED,
            syncError = null,
        ),
        spent = Money(BigDecimal("642.30"), PreviewCurrency),
        settled = Money(BigDecimal("642.30"), PreviewCurrency),
        previousMonthSpent = Money(BigDecimal("580.10"), PreviewCurrency),
    ),
    BudgetLine(
        categoryId = "dining",
        categoryName = "Restaurants",
        categoryColor = "#F97316",
        categoryIcon = "utensils-crossed",
        groupName = "Lifestyle",
        budget = Budget(
            id = "b2",
            categoryId = "dining",
            amount = Money(BigDecimal("300.00"), PreviewCurrency),
            month = PreviewMonth,
            isRecurring = true,
            syncState = SyncState.SYNCED,
            syncError = null,
        ),
        spent = Money(BigDecimal("255.10"), PreviewCurrency),
        settled = Money(BigDecimal("255.10"), PreviewCurrency),
        previousMonthSpent = Money(BigDecimal("280.00"), PreviewCurrency),
    ),
    BudgetLine(
        categoryId = "transport",
        categoryName = "Transport",
        categoryColor = "#3B82F6",
        categoryIcon = "car",
        groupName = null,
        budget = Budget(
            id = "b3",
            categoryId = "transport",
            amount = Money(BigDecimal("200.00"), PreviewCurrency),
            month = PreviewMonth,
            isRecurring = false,
            syncState = SyncState.PENDING_UPDATE,
            syncError = null,
        ),
        spent = Money(BigDecimal("85.40"), PreviewCurrency),
        settled = Money(BigDecimal("85.40"), PreviewCurrency),
        previousMonthSpent = Money(BigDecimal("160.00"), PreviewCurrency),
    ),
    BudgetLine(
        categoryId = "entertainment",
        categoryName = "Entertainment",
        categoryColor = "#A855F7",
        categoryIcon = "film",
        groupName = "Lifestyle",
        budget = Budget(
            id = "b4",
            categoryId = "entertainment",
            amount = Money(BigDecimal("100.00"), PreviewCurrency),
            month = PreviewMonth,
            isRecurring = false,
            syncState = SyncState.CONFLICT,
            syncError = BudgetSyncError.DUPLICATE,
        ),
        spent = Money(BigDecimal("20.00"), PreviewCurrency),
        settled = Money(BigDecimal("20.00"), PreviewCurrency),
        previousMonthSpent = PreviewZero,
    ),
    BudgetLine(
        categoryId = "health",
        categoryName = "Health",
        categoryColor = "#EF4444",
        categoryIcon = "pill",
        groupName = null,
        budget = null,
        spent = Money(BigDecimal("120.00"), PreviewCurrency),
        settled = Money(BigDecimal("120.00"), PreviewCurrency),
        previousMonthSpent = PreviewZero,
    ),
    BudgetLine(
        categoryId = "shopping",
        categoryName = "Shopping",
        categoryColor = "#EC4899",
        categoryIcon = "shopping-bag",
        groupName = null,
        budget = null,
        spent = Money(BigDecimal("89.99"), PreviewCurrency),
        settled = Money(BigDecimal("89.99"), PreviewCurrency),
        previousMonthSpent = PreviewZero,
    ),
)

private val PreviewLoadedPresentation = BudgetMonth(
    month = PreviewMonth,
    lines = PreviewBudgetLines,
    currency = PreviewCurrency,
    spendingFetchedAtEpochMillis = null,
).toPresentation()

private val PreviewEmptyPresentation = BudgetMonth(
    month = PreviewMonth,
    lines = emptyList(),
    currency = PreviewCurrency,
    spendingFetchedAtEpochMillis = null,
).toPresentation()

/** A loaded month of budgets, for the previews here and the screenshot tests (src/screenshotTest). */
@Composable
internal fun BudgetsScreenSample() {
    SecuroTheme {
        BudgetsScreen(
            uiState = BudgetsUiState(
                month = PreviewMonth,
                presentation = PreviewLoadedPresentation,
                pace = MonthPace(day = PREVIEW_DAY, days = PREVIEW_DAYS),
            ),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
            onDiscard = {},
            onOpenEditor = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun BudgetsLoadedPreview() {
    BudgetsScreenSample()
}

/** Phone, unfolded foldable, tablet and desktop. */
@PreviewScreenSizes
@Composable
private fun BudgetsFormFactorsPreview() {
    BudgetsScreenSample()
}

@PreviewLightDark
@Composable
private fun BudgetsPastMonthPreview() {
    SecuroTheme {
        BudgetsScreen(
            uiState = BudgetsUiState(
                month = LocalDate(2026, 8, 1),
                isCurrentMonth = false,
                currentMonth = PreviewMonth,
                lastMonth = PreviewMonth,
                presentation = PreviewLoadedPresentation,
            ),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
            onDiscard = {},
            onOpenEditor = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun BudgetsEmptyPreview() {
    SecuroTheme {
        BudgetsScreen(
            uiState = BudgetsUiState(month = PreviewMonth, presentation = PreviewEmptyPresentation),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
            onDiscard = {},
            onOpenEditor = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun BudgetsLoadingPreview() {
    SecuroTheme {
        BudgetsScreen(
            uiState = BudgetsUiState(month = PreviewMonth),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
            onDiscard = {},
            onOpenEditor = {},
        )
    }
}
