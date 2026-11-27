package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.ui.list.previewInvoice
import kotlinx.datetime.LocalDate

@PreviewLightDark
@LargeTextPreview
@Composable
private fun MakeRecurringScreenPreview() {
    SecuroTheme {
        MakeRecurringScreen(
            uiState = MakeRecurringUiState(
                invoice = previewInvoice(
                    "1",
                    "Northwind Traders",
                    InvoiceStatus.OPEN,
                    InvoiceState.OPEN,
                    "1240.00"
                ),
                form = AgreementForm(
                    frequency = ScheduleFrequency.QUARTERLY,
                    endType = ScheduleEndType.ON_DATE,
                    endDate = LocalDate(2027, 12, 31)
                ),
                isLoading = false,
            ),
            onNameChange = {},
            onFormChange = {},
            onSave = {},
            onBack = {},
        )
    }
}
