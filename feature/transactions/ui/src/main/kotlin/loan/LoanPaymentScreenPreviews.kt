package com.usesecuro.feature.transactions.ui.loan

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import java.math.BigDecimal

@PreviewLightDark
@LargeTextPreview
@Composable
private fun LoanPaymentScreenPreview() {
    SecuroTheme {
        LoanPaymentScreen(
            LoanPaymentUiState(
                isLoading = false,
                payment = Money(BigDecimal("1500.00"), CurrencyCode("USD")),
                rows = listOf(LoanRow("l1", "Mortgage", "1100", "400"), LoanRow("l2", "Student loan")),
            ),
            LoanPaymentActions(),
            onBack = {},
        )
    }
}
