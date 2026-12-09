package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewUsd = CurrencyCode("USD")

private val PreviewToday = LocalDate(2026, 9, 15)

private val PreviewAccounts = listOf(
    AccountOption(
        "acc-checking",
        "Checking",
        "USD",
        Money(BigDecimal("2450.10"), PreviewUsd),
        "Chase"
    ),
    AccountOption(
        "acc-savings",
        "Savings",
        "USD",
        Money(BigDecimal("12000.00"), PreviewUsd),
        "Chase"
    ),
    AccountOption(
        "acc-card",
        "Credit card",
        "USD",
        Money(BigDecimal("-640.00"), PreviewUsd),
        "Amex",
        billing = BillingCycle(closeDay = 5, dueDay = 15)
    ),
)

private val PreviewCategories = listOf(
    CategoryOption(
        id = "cat-groceries",
        name = "Groceries",
        color = "#F59E0B",
        groupName = "Everyday",
        icon = "shopping-cart"
    ),
    CategoryOption(
        id = "cat-transport",
        name = "Transport",
        color = "#3B82F6",
        groupName = "Everyday",
        icon = "car"
    ),
    CategoryOption(
        id = "cat-dining",
        name = "Dining out",
        color = "#F43F5E",
        groupName = "Leisure",
        icon = "utensils-crossed"
    ),
)

private val PreviewPayees = listOf(
    PayeeOption("payee-wholefoods", "Whole Foods", isFavorite = true),
    PayeeOption("payee-uber", "Uber", isFavorite = false),
)

private val PreviewCurrencies = listOf(
    SupportedCurrency(code = "USD", symbol = "$", name = "US Dollar", flag = "🇺🇸"),
    SupportedCurrency(code = "EUR", symbol = "€", name = "Euro", flag = "🇪🇺"),
)

private val PreviewExisting = Transaction(
    id = "t-groceries",
    accountId = "acc-checking",
    accountName = "Checking",
    categoryId = "cat-groceries",
    categoryName = "Groceries",
    categoryColor = "#F59E0B",
    description = "Whole Foods Market",
    categoryIcon = "shopping-cart",
    amount = Money(BigDecimal("84.32"), PreviewUsd),
    type = TransactionType.DEBIT,
    status = TransactionStatus.POSTED,
    source = TransactionSource.MANUAL,
    date = LocalDate(2026, 9, 12),
    listDate = LocalDate(2026, 9, 12),
    notes = "Weekly shop",
    payeeName = "Whole Foods",
    amountInPrimaryCurrency = null,
    isFxEstimate = false,
    transfer = null,
    installment = null,
    attachmentCount = 0,
    isRecurring = false,
    isIgnored = false,
    excludeFromReports = false,
    isShared = false,
    categoryIsNeutral = false,
    syncState = SyncState.SYNCED,
    syncError = null,
    payeeId = "payee-wholefoods",
)

private val PreviewNewState = TransactionEditorUiState(
    isLoading = false,
    isNew = true,
    form = TransactionForm(
        kind = TransactionKind.EXPENSE,
        accountId = "acc-checking",
        date = PreviewToday
    ),
    accounts = PreviewAccounts,
    categories = PreviewCategories,
    payees = PreviewPayees,
    currencies = PreviewCurrencies,
    primaryCurrency = "USD",
)

private val PreviewExistingState = TransactionEditorUiState(
    isLoading = false,
    isNew = false,
    form = TransactionForm(
        kind = TransactionKind.EXPENSE,
        amount = "84.32",
        description = "Whole Foods Market",
        accountId = "acc-checking",
        categoryId = "cat-groceries",
        payeeId = "payee-wholefoods",
        date = LocalDate(2026, 9, 12),
        notes = "Weekly shop",
    ),
    accounts = PreviewAccounts,
    categories = PreviewCategories,
    payees = PreviewPayees,
    currencies = PreviewCurrencies,
    primaryCurrency = "USD",
    transaction = PreviewExisting,
)

/** Bank-synced and renamed: the bank's text sits under the description with "Restore original". */
private val PreviewRenamedState = PreviewExistingState.copy(
    form = PreviewExistingState.form.copy(description = "Groceries for the week"),
    transaction = PreviewExisting.copy(
        description = "Groceries for the week",
        source = TransactionSource.SYNC,
        originalDescription = "WHOLEFDS MKT #10234",
        renameSupported = true,
    ),
)

/** A card purchase moved by hand to a later bill: the bill date shows under the date, with Clear. */
private val PreviewCardState = PreviewExistingState.copy(
    form = PreviewExistingState.form.copy(
        accountId = "acc-card",
        billDate = LocalDate(2026, 11, 15)
    ),
    transaction = PreviewExisting.copy(
        accountId = "acc-card",
        accountName = "Credit card",
        billDate = LocalDate(2026, 11, 15),
        listDate = LocalDate(2026, 11, 15)
    ),
)

private val PreviewEuroAccounts = PreviewAccounts + AccountOption(
    "acc-euro",
    "Euro savings",
    "EUR",
    Money(BigDecimal("3100.00"), CurrencyCode("EUR")),
    "N26"
)

/** A new transfer from dollars to euros: the amount received under the accounts, with the rate both imply. */
private val PreviewCrossCurrencyState = PreviewNewState.copy(
    form = TransactionForm(
        kind = TransactionKind.TRANSFER,
        amount = "500",
        amountReceived = "458.20",
        description = "Move to euro savings",
        accountId = "acc-checking",
        toAccountId = "acc-euro",
        date = PreviewToday,
    ),
    accounts = PreviewEuroAccounts,
)

/** The synced side money left: its own amount to edit, and what the other side received, read-only. */
private val PreviewCrossCurrencySyncedState = PreviewExistingState.copy(
    form = PreviewCrossCurrencyState.form.copy(amountReceived = ""),
    accounts = PreviewEuroAccounts,
    transaction = PreviewExisting.copy(
        id = "t-transfer-out",
        description = "Move to euro savings",
        amount = Money(BigDecimal("500.00"), PreviewUsd),
        source = TransactionSource.TRANSFER,
        categoryId = null,
        payeeId = null,
        transfer = TransferInfo(
            pairId = "pair-1",
            counterpartAccountId = "acc-euro",
            counterpartAccountName = "Euro savings",
            counterpartId = "t-transfer-in",
            counterpartAmount = Money(BigDecimal("458.20"), CurrencyCode("EUR")),
        ),
    ),
)

private val PreviewInvalidState = PreviewNewState.copy(
    form = PreviewNewState.form.copy(amount = "abc"),
    errors = setOf(TransactionFormError.INVALID_AMOUNT, TransactionFormError.DESCRIPTION_REQUIRED),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun TransactionEditorScreenNewExpensePreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewNewState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TransactionEditorScreenExistingPreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewExistingState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

private val PreviewRule = RecurringTransaction(
    id = "rule-groceries",
    description = "Whole Foods Market",
    amount = Money(BigDecimal("84.32"), PreviewUsd),
    amountInPrimaryCurrency = null,
    type = RecurringType.EXPENSE,
    frequency = RecurringFrequency.MONTHLY,
    weekendAdjustment = WeekendAdjustment.NONE,
    dayOfMonth = null,
    startDate = LocalDate(2026, 1, 12),
    endDate = null,
    accountId = "acc-checking",
    accountName = "Checking",
    categoryId = "cat-groceries",
    categoryName = "Groceries",
    categoryColor = "#F59E0B",
    nextOccurrence = LocalDate(2026, 10, 12),
    isActive = true,
    autoGenerate = true,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val PreviewLinkedState = PreviewExistingState.copy(
    transaction = PreviewExisting.copy(recurringId = PreviewRule.id, isRecurring = true),
    linkedRule = PreviewRule,
)

@PreviewLightDark
@Composable
private fun TransactionEditorScreenLinkedRulePreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewLinkedState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun LinkedRuleNoticePreview() {
    SecuroTheme {
        LinkedRuleNotice(rule = PreviewRule, canUnlink = true, onUnlink = {})
    }
}

@PreviewLightDark
@Composable
private fun TransactionEditorScreenRenamedBankSyncedPreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewRenamedState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TransactionEditorScreenCreditCardBillPreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewCardState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TransactionEditorScreenErrorsPreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewInvalidState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TransactionEditorScreenLoadingPreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = TransactionEditorUiState(form = TransactionForm(date = PreviewToday)),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TransactionEditorScreenCrossCurrencyTransferPreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewCrossCurrencyState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TransactionEditorScreenCrossCurrencySyncedTransferPreview() {
    SecuroTheme {
        TransactionEditorScreen(
            uiState = PreviewCrossCurrencySyncedState,
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onDiscard = {},
            onBack = {},
            attachments = {},
        )
    }
}
