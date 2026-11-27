package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAllocation
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachment
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachmentKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceInstallment
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLine
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.ui.list.previewInvoice
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val partlyPaid = previewInvoice(
    "1",
    "Contoso",
    InvoiceStatus.OPEN,
    InvoiceState.PARTIAL,
    "4000.00",
    balance = "3050.00",
    number = 42
).copy(
    subtotal = BigDecimal("3800.00"),
    taxTotal = BigDecimal("200.00"),
    notes = "Thank you for your business.",
    shareUrl = "https://securo.example.com/i/abc123",
    lines = listOf(
        InvoiceLine(
            "l1",
            "Design work",
            BigDecimal("20"),
            "h",
            BigDecimal("150.00"),
            BigDecimal("5"),
            BigDecimal("3000.00")
        ),
        InvoiceLine(
            "l2",
            "Hosting",
            BigDecimal("1"),
            null,
            BigDecimal("800.00"),
            null,
            BigDecimal("800.00")
        ),
    ),
    installments = listOf(
        InvoiceInstallment(
            "i1",
            0,
            "Deposit",
            LocalDate(2026, 10, 15),
            BigDecimal("2000.00"),
            BigDecimal("950.00"),
            InvoiceState.PARTIAL
        ),
        InvoiceInstallment(
            "i2",
            1,
            null,
            LocalDate(2026, 11, 15),
            BigDecimal("2000.00"),
            BigDecimal.ZERO,
            InvoiceState.OPEN
        ),
    ),
    allocations = listOf(
        InvoiceAllocation(
            "a1",
            BigDecimal("950.00"),
            "manual",
            0L,
            "Wire from Contoso",
            LocalDate(2026, 10, 12)
        )
    ),
)

private val noCallbacks = DetailCallbacks(
    onRefresh = {},
    onRetry = {},
    onEdit = {},
    onRecordPayment = {},
    onRecordDeduction = {},
    onOpenSchedule = {},
    onMakeRecurring = {},
    onUnlinkSchedule = {},
    onUnlinkPayment = {},
    onRemoveDeduction = {},
    onTransition = {},
    onDelete = {},
    onPreview = { _, _ -> },
    onClosePreview = {},
    onSave = { _, _ -> },
    onCreateLink = {},
    onRevokeLink = {},
    onCopyLink = {},
    onShareLink = {},
    onDismissMessage = {},
)

private val noDocumentCallbacks = DocumentCallbacks(
    onAdd = {},
    onUpdate = { _, _ -> },
    onDelete = {},
    onPreview = {},
    onSave = {},
    onRetry = {})

private val previewDocuments = InvoiceAttachmentsState(
    attachments = listOf(
        InvoiceAttachment(
            id = "d1",
            kind = InvoiceAttachmentKind.FISCAL,
            isPrimary = true,
            documentNumber = "NF-1042",
            issuedOn = LocalDate(2026, 10, 2),
            filename = "nf-1042.pdf",
            contentType = "application/pdf",
            size = 182_000,
            createdOn = LocalDate(2026, 10, 2),
        ),
        InvoiceAttachment(
            "d2",
            InvoiceAttachmentKind.CONTRACT,
            false,
            null,
            null,
            "contract.jpg",
            "image/jpeg",
            950_000,
            LocalDate(2026, 9, 30)
        ),
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun InvoiceDetailOpenPreview() {
    SecuroTheme {
        InvoiceDetailScreen(
            InvoiceDetailUiState(invoice = partlyPaid, isLoading = false),
            InvoiceFilesState(),
            previewDocuments,
            noDocumentCallbacks,
            noCallbacks,
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun InvoiceDetailDraftPreview() {
    val draft =
        previewInvoice("2", null, InvoiceStatus.DRAFT, InvoiceState.DRAFT, "250.00", number = null)
    SecuroTheme {
        InvoiceDetailScreen(
            InvoiceDetailUiState(invoice = draft, isLoading = false),
            InvoiceFilesState(busy = null),
            InvoiceAttachmentsState(attachments = emptyList()),
            noDocumentCallbacks,
            noCallbacks,
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun InvoiceDetailLoadingPreview() {
    SecuroTheme {
        InvoiceDetailScreen(
            InvoiceDetailUiState(),
            InvoiceFilesState(),
            previewDocuments,
            noDocumentCallbacks,
            noCallbacks,
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun InvoiceDetailErrorPreview() {
    SecuroTheme {
        InvoiceDetailScreen(
            InvoiceDetailUiState(
                error = InvoicesError.OFFLINE,
                isLoading = false
            ), InvoiceFilesState(), previewDocuments, noDocumentCallbacks, noCallbacks, onBack = {})
    }
}
