package com.usesecuro.feature.invoices.ui.list

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.AgingBuckets
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSummary
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewIssueDate = LocalDate(2026, 10, 2)
private val PreviewDueDate = LocalDate(2026, 11, 1)

internal fun previewInvoice(
    id: String,
    payee: String?,
    status: InvoiceStatus,
    state: InvoiceState,
    total: String,
    balance: String = total,
    number: Int? = 12,
    daysOverdue: Int = 0,
) = Invoice(
    id = id,
    payeeId = payee?.let { "payee-$id" },
    payeeName = payee,
    direction = InvoiceDirection.RECEIVABLE,
    isImported = false,
    number = number,
    series = null,
    externalNumber = null,
    issuedPrefix = number?.let { "INV-" },
    status = status,
    state = state,
    issueDate = PreviewIssueDate,
    dueDate = PreviewDueDate,
    currency = "USD",
    subtotal = BigDecimal(total),
    discount = BigDecimal.ZERO,
    taxTotal = BigDecimal.ZERO,
    total = BigDecimal(total),
    amountPaid = BigDecimal(total) - BigDecimal(balance),
    amountDeducted = BigDecimal.ZERO,
    balance = BigDecimal(balance),
    daysOverdue = daysOverdue,
    nextDueDate = PreviewDueDate,
    notes = null,
    internalNotes = null,
    shareUrl = null,
    scheduleName = null,
)

private val previewState = InvoicesUiState(
    year = 2026,
    years = listOf(2026, 2025),
    counts = mapOf(
        InvoiceFilter.ALL to 4,
        InvoiceFilter.OPEN to 2,
        InvoiceFilter.OVERDUE to 1,
        InvoiceFilter.PAID to 1,
        InvoiceFilter.DRAFT to 1
    ),
    summary = InvoiceSummary(
        outstanding = BigDecimal("4250.00"),
        overdueAmount = BigDecimal("1200.00"),
        overdueCount = 1,
        receivedThisMonth = BigDecimal("3100.00"),
        buckets = AgingBuckets(
            BigDecimal("3050.00"),
            BigDecimal("1200.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO
        ),
    ),
    invoices = listOf(
        previewInvoice(
            "1",
            "Northwind Traders",
            InvoiceStatus.OPEN,
            InvoiceState.OVERDUE,
            "1200.00",
            number = 41,
            daysOverdue = 12
        ),
        previewInvoice(
            "2",
            "Contoso",
            InvoiceStatus.OPEN,
            InvoiceState.PARTIAL,
            "4000.00",
            balance = "3050.00",
            number = 42
        ),
        previewInvoice(
            "3",
            "Fabrikam",
            InvoiceStatus.OPEN,
            InvoiceState.PAID,
            "3100.00",
            balance = "0.00",
            number = 40
        ),
        previewInvoice("4", null, InvoiceStatus.DRAFT, InvoiceState.DRAFT, "250.00", number = null),
    ),
    primaryCurrency = "USD",
)

private val noActions = InvoicesActions(
    onRefresh = {},
    onRetry = {},
    onDirection = {},
    onFilter = {},
    onYear = {},
    onLoadMore = {},
    onOpen = {},
    onCreate = {},
    onSettings = {},
    onSchedules = {},
    onProducts = {},
    onDismissMessage = {},
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun InvoicesListPreview() {
    SecuroTheme { InvoicesScreen(previewState, noActions, onBack = {}) }
}

/** As Plan's pane: no bar of its own, the tools in a menu beside the switch. */
@PreviewLightDark
@Composable
private fun InvoicesPanePreview() {
    SecuroTheme { InvoicesScreen(previewState, noActions, embedded = true) }
}

@PreviewLightDark
@Composable
private fun InvoicesLoadingPreview() {
    SecuroTheme { InvoicesScreen(InvoicesUiState(), noActions, onBack = {}) }
}

@PreviewLightDark
@Composable
private fun InvoicesEmptyPreview() {
    SecuroTheme {
        InvoicesScreen(
            previewState.copy(
                invoices = emptyList(),
                filter = InvoiceFilter.OVERDUE
            ), noActions, onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun InvoicesNotAvailablePreview() {
    SecuroTheme { InvoicesScreen(InvoicesUiState(isNotAvailable = true), noActions, onBack = {}) }
}

@PreviewLightDark
@Composable
private fun InvoicesErrorPreview() {
    SecuroTheme {
        InvoicesScreen(
            InvoicesUiState(error = InvoicesError.OFFLINE),
            noActions,
            onBack = {})
    }
}
