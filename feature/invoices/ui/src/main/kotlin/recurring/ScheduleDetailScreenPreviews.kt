package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.ui.list.previewInvoice
import kotlinx.datetime.LocalDate

private val noCallbacks = ScheduleCallbacks(
    onRefresh = {},
    onRetry = {},
    onEdit = {},
    onEditTerm = {},
    onOpenInvoice = {},
    onPause = {},
    onResume = {},
    onEnd = { _, _ -> },
    onGenerate = {},
    onDelete = {},
    onOpenLink = {},
    onLinkInvoice = {},
    onLinkPeriod = {},
    onLink = {},
    onCloseLink = {},
    onDismissMessage = {},
)

private val previewInvoices = listOf(
    previewInvoice(
        "1",
        "Northwind Traders",
        InvoiceStatus.OPEN,
        InvoiceState.OPEN,
        "1240.00",
        number = 41
    )
        .copy(
            scheduleId = "s",
            periodStart = LocalDate(2026, 10, 1),
            periodEnd = LocalDate(2026, 10, 31)
        ),
    previewInvoice(
        "2",
        "Northwind Traders",
        InvoiceStatus.OPEN,
        InvoiceState.PAID,
        "1240.00",
        balance = "0.00",
        number = 37
    )
        .copy(
            scheduleId = "s",
            periodStart = LocalDate(2026, 9, 1),
            periodEnd = LocalDate(2026, 9, 30)
        ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ScheduleDetailScreenPreview() {
    SecuroTheme {
        ScheduleDetailScreen(
            uiState = ScheduleDetailUiState(
                schedule = previewSchedule("s", "Northwind retainer"),
                invoices = previewInvoices,
                numberPrefix = "INV-"
            ),
            link = LinkUiState(),
            callbacks = noCallbacks,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun ScheduleDetailScreenPausedPreview() {
    SecuroTheme {
        ScheduleDetailScreen(
            uiState = ScheduleDetailUiState(
                schedule = previewSchedule(
                    "s",
                    "Support plan",
                    status = ScheduleStatus.PAUSED
                ).copy(pausedByFailures = true),
                invoices = emptyList(),
            ),
            link = LinkUiState(),
            callbacks = noCallbacks,
            onBack = {},
        )
    }
}
