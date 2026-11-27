package com.usesecuro.feature.reports.ui.statement

import java.math.BigDecimal
import kotlinx.datetime.minus
import kotlinx.datetime.DatePeriod
import com.usesecuro.feature.reports.repositoryapi.StatementSection
import com.usesecuro.feature.reports.repositoryapi.StatementRow
import com.usesecuro.feature.reports.repositoryapi.CategoryStatement
import com.usesecuro.core.model.CurrencyCode
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.reports.repositoryapi.ReportsError

private val PreviewMonth = LocalDate(2026, 11, 1)

@PreviewLightDark
@Composable
private fun CategoryStatementScreenPreview() {
    SecuroTheme {
        CategoryStatementScreen(
            uiState = CategoryStatementUiState(
                PreviewMonth,
                PreviewMonth,
                previewStatement(PreviewMonth),
                isLoading = false
            ),
            onBack = {},
            onSelectMonth = {},
            onRetry = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryStatementScreenOfflinePreview() {
    SecuroTheme {
        CategoryStatementScreen(
            uiState = CategoryStatementUiState(
                PreviewMonth,
                PreviewMonth,
                isLoading = false,
                error = ReportsError.OFFLINE
            ),
            onBack = {},
            onSelectMonth = {},
            onRetry = {},
        )
    }
}

/** A statement for previews and tests. */
private fun previewStatement(month: LocalDate): CategoryStatement {
    val usd = CurrencyCode("USD")
    fun row(
        key: String,
        label: String?,
        vararg values: String,
        children: List<StatementRow> = emptyList()
    ) =
        StatementRow(key, label, null, null, values.map(::BigDecimal), children)
    return CategoryStatement(
        currency = usd,
        months = listOf(month, month.minus(DatePeriod(months = 1))),
        income = StatementSection(
            listOf(BigDecimal("4200"), BigDecimal("4000")),
            listOf(row("g1", "Salary", "4200", "4000"))
        ),
        expenses = StatementSection(
            listOf(BigDecimal("-1850"), BigDecimal("-1700")),
            listOf(
                row(
                    "g2",
                    "Housing",
                    "-1200",
                    "-1200",
                    children = listOf(row("c1", "Rent", "-1200", "-1200"))
                ),
                row("g3", "Food", "-500", "-420"),
                row("u", null, "-150", "-80"),
            ),
        ),
    )
}
