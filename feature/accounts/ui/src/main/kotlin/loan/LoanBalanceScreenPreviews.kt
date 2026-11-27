package com.usesecuro.feature.accounts.ui.loan

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.CategoryOption
import java.math.BigDecimal

@PreviewLightDark
@Composable
private fun LoanBalanceScreenPreview() {
    SecuroTheme {
        LoanBalanceScreen(
            uiState = LoanBalanceUiState(
                today = LocalDate(2026, 11, 19),
                isLoading = false,
                accountName = "Car loan",
                currency = "USD",
                owedNow = Money(BigDecimal("12450.00"), CurrencyCode("USD")),
                balance = "12610.35",
                categories = listOf(
                    CategoryOption(
                        id = "fees",
                        name = "Bank fees",
                        color = "#64748B",
                        groupName = "Finance",
                        icon = "landmark"
                    ),
                ),
                categoryId = "fees",
            ),
            onAction = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun LoanBalanceMatchedPreview() {
    SecuroTheme {
        LoanBalanceScreen(
            uiState = LoanBalanceUiState(
                today = LocalDate(2026, 11, 19),
                isLoading = false,
                accountName = "Car loan",
                currency = "USD",
                owedNow = Money(BigDecimal("12450.00"), CurrencyCode("USD")),
                balance = "12450",
                alreadyMatched = true,
            ),
            onAction = {},
            onBack = {},
        )
    }
}
