package com.usesecuro.feature.budgets.ui.suggestions

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.budgets.repositoryapi.BudgetSuggestion
import java.math.BigDecimal

private fun suggestion(id: String, name: String, amount: String, hasBudget: Boolean = false) =
    BudgetSuggestion(
        id,
        name,
        "utensils",
        "#F97316",
        Money(BigDecimal(amount), CurrencyCode("USD")),
        hasBudget
    )

@PreviewLightDark
@Composable
private fun BudgetSuggestionsScreenPreview() {
    SecuroTheme {
        BudgetSuggestionsScreen(
            uiState = BudgetSuggestionsUiState(
                month = LocalDate(2026, 11, 1),
                suggestions = listOf(
                    suggestion("food", "Food", "420.00"),
                    suggestion("fun", "Leisure", "120.00", hasBudget = true)
                ),
                picked = setOf("food"),
                isLoading = false,
            ),
            actions = SuggestionActions(),
        )
    }
}
