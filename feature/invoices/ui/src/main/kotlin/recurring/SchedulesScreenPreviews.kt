package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.ScheduleCurrencySummary
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleSummary
import com.usesecuro.feature.invoices.repositoryapi.ScheduleTerm
import com.usesecuro.feature.invoices.repositoryapi.TermLine
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewStart = LocalDate(2026, 1, 1)
private val PreviewRaise = LocalDate(2027, 1, 1)
private val PreviewNextPeriod = LocalDate(2026, 11, 1)

internal fun previewTerm(id: String, from: LocalDate, amount: String) = ScheduleTerm(
    id = id,
    effectiveFrom = from,
    lines = listOf(
        TermLine("Monthly retainer", BigDecimal.ONE, null, BigDecimal(amount), null),
        TermLine("Hosting", BigDecimal.ONE, null, BigDecimal("40"), null)
    ),
    discount = BigDecimal.ZERO,
    subtotal = BigDecimal(amount) + BigDecimal("40"),
    taxTotal = BigDecimal.ZERO,
    total = BigDecimal(amount) + BigDecimal("40"),
)

internal fun previewSchedule(
    id: String,
    name: String,
    status: ScheduleStatus = ScheduleStatus.ACTIVE,
    frequency: ScheduleFrequency = ScheduleFrequency.MONTHLY,
    pastDue: Int = 0,
): InvoiceSchedule {
    val current = previewTerm("t1", PreviewStart, "1200")
    val raise = previewTerm("t2", PreviewRaise, "1350")
    return InvoiceSchedule(
        id = id,
        name = name,
        payeeId = "p1",
        payeeName = "Northwind Traders",
        status = status,
        pausedByFailures = false,
        endedAt = null,
        endReason = null,
        frequency = frequency,
        startDate = PreviewStart,
        endType = ScheduleEndType.NEVER,
        endDate = null,
        endCount = null,
        paymentTermsDays = 15,
        currency = "USD",
        notes = null,
        consecutiveFailures = 0,
        terms = listOf(current, raise),
        currentTerm = current,
        nextTerm = raise,
        monthlyAmount = BigDecimal("1240.00"),
        nextPeriodStart = PreviewNextPeriod,
        invoiceCount = 10,
        amountInvoiced = BigDecimal("12400.00"),
        amountPaid = BigDecimal("11160.00"),
        pastDueCount = pastDue,
    )
}

private val previewSummary = ScheduleSummary(
    activeCount = 2,
    pausedCount = 1,
    endedCount = 3,
    byCurrency = listOf(
        ScheduleCurrencySummary(
            "USD",
            BigDecimal("1690.00"),
            2,
            1,
            BigDecimal("300.00"),
            1
        )
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun SchedulesScreenPreview() {
    SecuroTheme {
        SchedulesScreen(
            uiState = SchedulesUiState(
                summary = previewSummary,
                schedules = listOf(
                    previewSchedule("1", "Northwind retainer", pastDue = 1),
                    previewSchedule("2", "Support plan", frequency = ScheduleFrequency.QUARTERLY),
                ),
            ),
            onRefresh = {},
            onRetry = {},
            onStatus = {},
            onOpen = {},
            onCreate = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SchedulesScreenEmptyPreview() {
    SecuroTheme {
        SchedulesScreen(
            uiState = SchedulesUiState(
                status = null,
                summary = ScheduleSummary(0, 0, 0, emptyList()),
                schedules = emptyList()
            ),
            onRefresh = {},
            onRetry = {},
            onStatus = {},
            onOpen = {},
            onCreate = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}
