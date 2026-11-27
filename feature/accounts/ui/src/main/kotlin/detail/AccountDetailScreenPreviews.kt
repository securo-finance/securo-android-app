package com.usesecuro.feature.accounts.ui.detail

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.DateRange
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountSummary
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.CreditCardBill
import com.usesecuro.feature.accounts.repositoryapi.CreditCardDetails
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val Usd = CurrencyCode("USD")

private val CheckingAccount = Account(
    id = "acc-1",
    name = "Everyday Checking",
    type = AccountType.CHECKING,
    currency = Usd,
    currentBalance = Money(BigDecimal("4821.37"), Usd),
    balanceInPrimaryCurrency = null,
    openingBalance = Money(BigDecimal("1500.00"), Usd),
    institutionName = "First Bank",
    institutionLogoUrl = null,
    maskedNumber = "4821",
    isBankConnected = false,
    isClosed = false,
    creditCard = null,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val CreditCardAccount = Account(
    id = "acc-2",
    name = "Travel Card",
    type = AccountType.CREDIT_CARD,
    currency = Usd,
    currentBalance = Money(BigDecimal("-1245.90"), Usd),
    balanceInPrimaryCurrency = null,
    openingBalance = Money(BigDecimal("0.00"), Usd),
    institutionName = "Globe Credit",
    institutionLogoUrl = null,
    maskedNumber = "9012",
    isBankConnected = true,
    isClosed = false,
    creditCard = CreditCardDetails(
        creditLimit = Money(BigDecimal("5000.00"), Usd),
        availableCredit = Money(BigDecimal("3754.10"), Usd),
        statementCloseDay = 25,
        paymentDueDay = 5,
        nextCloseDate = LocalDate(2026, 9, 25),
        nextDueDate = LocalDate(2026, 10, 5),
        minimumPayment = Money(BigDecimal("62.30"), Usd),
        cardBrand = "Visa",
    ),
    syncState = SyncState.SYNCED,
    syncError = null,
)

private val MonthSummary = AccountSummary(
    range = DateRange(LocalDate(2026, 9, 1), LocalDate(2026, 9, 30)),
    openingBalance = Money(BigDecimal("3950.12"), Usd),
    currentBalance = Money(BigDecimal("4821.37"), Usd),
    income = Money(BigDecimal("3200.00"), Usd),
    expenses = Money(BigDecimal("2328.75"), Usd),
    projectedIncome = Money(BigDecimal("500.00"), Usd),
    projectedExpenses = Money(BigDecimal("410.00"), Usd),
)

private val Bills = listOf(
    CreditCardBill(
        "bill-1",
        LocalDate(2026, 9, 5),
        Money(BigDecimal("980.45"), Usd),
        Money(BigDecimal("49.02"), Usd)
    ),
    CreditCardBill(
        "bill-2",
        LocalDate(2026, 8, 5),
        Money(BigDecimal("1120.10"), Usd),
        Money(BigDecimal("56.00"), Usd)
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AccountDetailScreenLoadedPreview() {
    SecuroTheme {
        AccountDetailScreen(
            uiState = AccountDetailUiState(
                isLoading = false,
                account = CheckingAccount,
                summary = Remote.Loaded(MonthSummary)
            ),
            onAction = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AccountDetailScreenCreditCardPreview() {
    SecuroTheme {
        AccountDetailScreen(
            uiState = AccountDetailUiState(
                isLoading = false,
                account = CreditCardAccount,
                summary = Remote.Loaded(MonthSummary),
                bills = Remote.Loaded(Bills),
            ),
            onAction = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AccountDetailScreenLoadingPreview() {
    SecuroTheme {
        AccountDetailScreen(
            uiState = AccountDetailUiState(), onAction = {}, onEdit = {},
            onBack = {})
    }
}

/** A closed account whose change the server refused, while this month's figures failed to load. */
@PreviewLightDark
@Composable
private fun AccountDetailScreenConflictErrorPreview() {
    SecuroTheme {
        AccountDetailScreen(
            uiState = AccountDetailUiState(
                isLoading = false,
                account = CheckingAccount.copy(
                    isClosed = true,
                    syncState = SyncState.CONFLICT,
                    syncError = "The server refused this change.",
                ),
                summary = Remote.Failed(AccountsError.OFFLINE),
            ),
            onAction = {},
            onEdit = {},
            onBack = {},
        )
    }
}

/** A change made offline and not synced yet, with a sync in progress. */
@PreviewLightDark
@Composable
private fun AccountDetailScreenPendingPreview() {
    SecuroTheme {
        AccountDetailScreen(
            uiState = AccountDetailUiState(
                isLoading = false,
                account = CheckingAccount.copy(syncState = SyncState.PENDING_UPDATE),
                summary = Remote.Loading,
                isWorking = true,
            ),
            onAction = {},
            onEdit = {},
            onBack = {},
        )
    }
}
