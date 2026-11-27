package com.usesecuro.feature.invoices.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import com.usesecuro.feature.invoices.ui.list.previewInvoice
import kotlinx.datetime.LocalDate

private val previewPayees = listOf(
    PayeeOption("p1", "Contoso", isFavorite = true),
    PayeeOption("p2", "Fabrikam", isFavorite = false)
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun InvoiceEditorTotalPreview() {
    SecuroTheme {
        InvoiceEditorScreen(
            uiState = InvoiceEditorUiState(
                direction = InvoiceDirection.RECEIVABLE,
                form = InvoiceForm(
                    issueDate = LocalDate(2026, 10, 28),
                    payeeId = "p1",
                    currency = "USD",
                    total = "1200.00"
                ),
                isNew = true,
                isLoading = false,
                settings = InvoiceSettings(issuesOnCreate = true),
                payees = previewPayees,
            ),
            onFormChange = {},
            onSave = {},
            createPayee = null,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun InvoiceEditorLinesPreview() {
    SecuroTheme {
        InvoiceEditorScreen(
            uiState = InvoiceEditorUiState(
                direction = InvoiceDirection.RECEIVABLE,
                form = InvoiceForm(
                    issueDate = LocalDate(2026, 10, 28),
                    payeeId = "p2",
                    currency = "EUR",
                    useLines = true,
                    lines = listOf(
                        LineForm(0, "Design work", "20", "h", "150", "5"),
                        LineForm(1, "Hosting", "1", "", "800", ""),
                    ),
                    discount = "100",
                    installments = listOf(
                        InstallmentForm(2, LocalDate(2026, 11, 28), "1900.00", "Deposit"),
                        InstallmentForm(3, LocalDate(2026, 12, 28), "1900.00"),
                    ),
                ),
                isNew = true,
                isLoading = false,
                settings = InvoiceSettings(taxFields = TaxFields.OPTIONAL),
                payees = previewPayees,
                showErrors = true,
            ),
            onFormChange = {},
            onSave = {},
            createPayee = null,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun InvoiceEditorNotesOnlyPreview() {
    val issued = previewInvoice("1", "Contoso", InvoiceStatus.OPEN, InvoiceState.OPEN, "1200.00")
    SecuroTheme {
        InvoiceEditorScreen(
            uiState = InvoiceEditorUiState(
                direction = InvoiceDirection.RECEIVABLE,
                form = issued.toForm().copy(notes = "Paid by wire, please."),
                isNew = false,
                isLoading = false,
                invoice = issued,
            ),
            onFormChange = {},
            onSave = {},
            createPayee = null,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun InvoiceEditorLoadingPreview() {
    SecuroTheme {
        InvoiceEditorScreen(
            uiState = InvoiceEditorUiState(
                direction = InvoiceDirection.PAYABLE,
                form = InvoiceForm(issueDate = LocalDate(2026, 10, 28)),
                isNew = true
            ),
            onFormChange = {},
            onSave = {},
            createPayee = null,
            onBack = {},
        )
    }
}
