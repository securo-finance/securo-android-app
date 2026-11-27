package com.usesecuro.feature.invoices.ui.settle

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLink
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.PaymentCandidate
import com.usesecuro.feature.invoices.ui.list.previewInvoice
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val previewOpen =
    previewInvoice("i1", "Contoso", InvoiceStatus.OPEN, InvoiceState.OPEN, total = "1200.00")

private val previewCandidates = listOf(
    PaymentCandidate(
        "t1",
        "Wire from Contoso",
        LocalDate(2026, 10, 20),
        BigDecimal("1150.00"),
        "USD"
    ),
    PaymentCandidate(
        "t2",
        "Card settlement",
        LocalDate(2026, 10, 18),
        BigDecimal("900.00"),
        "USD",
        listOf(InvoiceLink("other", BigDecimal("400.00")))
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun RecordPaymentScreenPreview() {
    SecuroTheme {
        RecordPaymentScreen(
            uiState = RecordPaymentUiState(
                invoice = previewOpen,
                candidates = previewCandidates,
                form = PaymentForm(
                    transactionId = "t1",
                    amount = "1150.00",
                    differenceKind = DeductionKind.GATEWAY_FEE
                ),
                isLoading = false,
            ),
            onSelect = {},
            onFormChange = {},
            onSave = {},
            onRetry = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RecordPaymentEmptyPreview() {
    SecuroTheme {
        RecordPaymentScreen(
            RecordPaymentUiState(invoice = previewOpen, isLoading = false),
            onSelect = {},
            onFormChange = {},
            onSave = {},
            onRetry = {},
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun RecordDeductionScreenPreview() {
    SecuroTheme {
        RecordDeductionScreen(
            uiState = RecordDeductionUiState(
                invoice = previewOpen,
                form = DeductionForm(amount = "50.00", taxKind = "irrf"),
                isLoading = false
            ),
            onFormChange = {},
            onSave = {},
            onRetry = {},
            onBack = {},
        )
    }
}
