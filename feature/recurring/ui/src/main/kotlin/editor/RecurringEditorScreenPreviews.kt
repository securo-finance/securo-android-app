package com.usesecuro.feature.recurring.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewAccounts = listOf(
    AccountOption(
        id = "checking",
        name = "Checking",
        currency = "USD",
        balance = Money(BigDecimal("3250.75"), CurrencyCode("USD")),
        detail = "First Bank",
    ),
    AccountOption(
        id = "card",
        name = "Credit card",
        currency = "USD",
        balance = Money(BigDecimal("-420.10"), CurrencyCode("USD")),
    ),
)

private val PreviewCategories = listOf(
    CategoryOption(
        id = "housing",
        name = "Housing",
        color = "#6366F1",
        groupName = "Home",
        icon = "house"
    ),
    CategoryOption(
        id = "entertainment",
        name = "Entertainment",
        color = "#F59E0B",
        groupName = "Leisure",
        icon = "tv"
    ),
)

private val PreviewCurrencies = listOf(
    SupportedCurrency(code = "USD", symbol = "$", name = "US Dollar", flag = "🇺🇸"),
    SupportedCurrency(code = "EUR", symbol = "€", name = "Euro", flag = "🇪🇺"),
)

private val PreviewStartDate = LocalDate(2026, 9, 15)

private val PreviewRule = RecurringTransaction(
    id = "rent",
    description = "Apartment rent",
    amount = Money(BigDecimal("1450.00"), CurrencyCode("USD")),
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
    syncState = SyncState.PENDING_UPDATE,
    syncError = null,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun RecurringEditorScreenNewPreview() {
    SecuroTheme {
        RecurringEditorScreen(
            uiState = RecurringEditorUiState(
                isLoading = false,
                isNew = true,
                form = RecurringForm(startDate = PreviewStartDate),
                accounts = PreviewAccounts,
                categories = PreviewCategories,
                currencies = PreviewCurrencies,
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecurringEditorScreenEditPreview() {
    SecuroTheme {
        RecurringEditorScreen(
            uiState = RecurringEditorUiState(
                isLoading = false,
                isNew = false,
                form = RecurringForm(
                    type = RecurringType.EXPENSE,
                    amount = "1450.00",
                    description = "Apartment rent",
                    accountId = "checking",
                    categoryId = "housing",
                    frequency = RecurringFrequency.MONTHLY,
                    dayOfMonth = "5",
                    weekendAdjustment = WeekendAdjustment.PREVIOUS_FRIDAY,
                    startDate = LocalDate(2025, 1, 5),
                    endDate = LocalDate(2027, 12, 31),
                ),
                accounts = PreviewAccounts,
                categories = PreviewCategories,
                currencies = PreviewCurrencies,
                rule = PreviewRule,
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

/** A subscription billed in euros on a dollar card. */
@PreviewLightDark
@Composable
private fun RecurringEditorScreenOtherCurrencyPreview() {
    SecuroTheme {
        RecurringEditorScreen(
            uiState = RecurringEditorUiState(
                isLoading = false,
                isNew = true,
                form = RecurringForm(
                    amount = "9.99",
                    currency = "EUR",
                    description = "Music streaming",
                    accountId = "card",
                    categoryId = "entertainment",
                    startDate = PreviewStartDate,
                ),
                accounts = PreviewAccounts,
                categories = PreviewCategories,
                currencies = PreviewCurrencies,
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecurringEditorScreenErrorsPreview() {
    SecuroTheme {
        RecurringEditorScreen(
            uiState = RecurringEditorUiState(
                isLoading = false,
                isNew = true,
                form = RecurringForm(
                    amount = "12,3,4",
                    description = "Streaming subscription",
                    accountId = "card",
                    frequency = RecurringFrequency.MONTHLY,
                    dayOfMonth = "34",
                    startDate = PreviewStartDate,
                    endDate = LocalDate(2026, 8, 1),
                ),
                accounts = PreviewAccounts,
                categories = PreviewCategories,
                currencies = PreviewCurrencies,
                errors = setOf(
                    RecurringFormError.DUPLICATE,
                    RecurringFormError.INVALID_AMOUNT,
                    RecurringFormError.INVALID_DAY,
                    RecurringFormError.END_BEFORE_START,
                ),
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecurringEditorScreenLoadingPreview() {
    SecuroTheme {
        RecurringEditorScreen(
            uiState = RecurringEditorUiState(form = RecurringForm(startDate = PreviewStartDate)),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
