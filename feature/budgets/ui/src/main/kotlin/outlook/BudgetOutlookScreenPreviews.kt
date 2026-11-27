package com.usesecuro.feature.budgets.ui.outlook

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.budgets.repositoryapi.BudgetOutlook
import com.usesecuro.feature.budgets.repositoryapi.ForecastMonth
import com.usesecuro.feature.budgets.repositoryapi.RolloverLine
import java.math.BigDecimal

private fun usd(amount: String) = Money(BigDecimal(amount), CurrencyCode("USD"))

@PreviewLightDark
@Composable
private fun BudgetOutlookScreenPreview() {
    val month = LocalDate(2026, 11, 1)
    SecuroTheme {
        BudgetOutlookScreen(
            uiState = BudgetOutlookUiState(
                month = month,
                outlook = BudgetOutlook(
                    month = month,
                    budgeted = usd("1500.00"),
                    spent = usd("900.00"),
                    projected = usd("1350.00"),
                    surplus = usd("150.00"),
                    categories = listOf(
                        RolloverLine(
                            "Food",
                            usd("500.00"),
                            usd("560.00"),
                            usd("-60.00")
                        )
                    ),
                    forecast = listOf(
                        ForecastMonth(
                            LocalDate(2026, 12, 1),
                            usd("1500.00"),
                            usd("1400.00"),
                            usd("100.00")
                        )
                    ),
                ),
                isLoading = false,
            ),
            onBack = {},
            onRetry = {},
        )
    }
}
