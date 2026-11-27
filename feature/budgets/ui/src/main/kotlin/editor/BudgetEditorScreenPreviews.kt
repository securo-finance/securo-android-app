package com.usesecuro.feature.budgets.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.budgets.repositoryapi.Budget
import com.usesecuro.feature.budgets.repositoryapi.BudgetEditScope
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewCurrency = CurrencyCode("USD")
private val PreviewMonth = LocalDate(2026, 9, 1)

private val PreviewCategories = listOf(
    CategoryOption(
        id = "groceries",
        name = "Groceries",
        color = "#22C55E",
        groupName = "Essentials",
        icon = "shopping-cart"
    ),
    CategoryOption(
        id = "utilities",
        name = "Electricity",
        color = "#EAB308",
        groupName = "Essentials",
        icon = "lightbulb"
    ),
    CategoryOption(
        id = "dining",
        name = "Restaurants",
        color = "#F97316",
        groupName = "Lifestyle",
        icon = "utensils-crossed"
    ),
    CategoryOption(id = "transport", name = "Transport", color = "#3B82F6", icon = "car"),
)

private val PreviewBudget = Budget(
    id = "b1",
    categoryId = "groceries",
    amount = Money(BigDecimal("600.00"), PreviewCurrency),
    month = LocalDate(2026, 6, 1),
    isRecurring = true,
    syncState = SyncState.SYNCED,
    syncError = null,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun BudgetEditorNewPreview() {
    SecuroTheme {
        BudgetEditorScreen(
            uiState = BudgetEditorUiState(
                month = PreviewMonth,
                isNew = true,
                isLoading = false,
                categories = PreviewCategories,
                categoryId = "dining",
                amount = "300",
                currency = PreviewCurrency,
                spent = Money(BigDecimal("255.10"), PreviewCurrency),
                previousMonthSpent = Money(BigDecimal("280.00"), PreviewCurrency),
            ),
            onCategorySelected = {},
            onAmountChange = {},
            onRecurringChange = {},
            onScopeChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun BudgetEditorEditRecurringPreview() {
    SecuroTheme {
        BudgetEditorScreen(
            uiState = BudgetEditorUiState(
                month = PreviewMonth,
                isNew = false,
                isLoading = false,
                categories = PreviewCategories,
                categoryId = "groceries",
                amount = "600.00",
                budget = PreviewBudget,
                scopes = listOf(
                    BudgetEditScope.FROM_MONTH,
                    BudgetEditScope.ONLY_MONTH,
                    BudgetEditScope.ALL_MONTHS
                ),
                scope = BudgetEditScope.FROM_MONTH,
                currency = PreviewCurrency,
                spent = Money(BigDecimal("642.30"), PreviewCurrency),
            ),
            onCategorySelected = {},
            onAmountChange = {},
            onRecurringChange = {},
            onScopeChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun BudgetEditorErrorsPreview() {
    SecuroTheme {
        BudgetEditorScreen(
            uiState = BudgetEditorUiState(
                month = PreviewMonth,
                isNew = true,
                isLoading = false,
                categories = PreviewCategories,
                amount = "abc",
                isRecurring = false,
                currency = PreviewCurrency,
                errors = setOf(BudgetFormError.CATEGORY_REQUIRED, BudgetFormError.INVALID_AMOUNT),
            ),
            onCategorySelected = {},
            onAmountChange = {},
            onRecurringChange = {},
            onScopeChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun BudgetEditorLoadingPreview() {
    SecuroTheme {
        BudgetEditorScreen(
            uiState = BudgetEditorUiState(month = PreviewMonth, isNew = true),
            onCategorySelected = {},
            onAmountChange = {},
            onRecurringChange = {},
            onScopeChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
