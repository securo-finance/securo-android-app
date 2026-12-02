package com.usesecuro.feature.reports.ui.plugin

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.reports.repositoryapi.ChartSeries
import com.usesecuro.feature.reports.repositoryapi.PluginReport
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import com.usesecuro.feature.reports.repositoryapi.PluginReportRow
import com.usesecuro.feature.reports.repositoryapi.ProgressItem
import com.usesecuro.feature.reports.repositoryapi.ReportBlock
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.repositoryapi.TableColumn
import com.usesecuro.feature.reports.repositoryapi.ValueFormat

private val PreviewShares = listOf(1200.0, 340.0, 300.0)

private val PreviewInfo = PluginReportInfo("acme/fixed-costs", "Fixed costs", "fixed", "Fixed costs", "Your recurring costs by month")

@PreviewLightDark
@Composable
private fun PluginReportsListPreview() {
    SecuroTheme {
        Surface {
            PluginReportsList(
                reports = listOf(PreviewInfo, PluginReportInfo("acme/spend", "Spending", "top", "Top payees", null)),
                onOpen = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun PluginReportScreenPreview() {
    SecuroTheme {
        PluginReportScreen(
            uiState = PluginReportUiState(info = PreviewInfo, isLoading = false, report = previewCodeReport()),
            onBack = {},
            onSelectPeriod = {},
            onRetry = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PluginReportScreenRowsPreview() {
    SecuroTheme {
        PluginReportScreen(
            uiState = PluginReportUiState(
                info = PreviewInfo,
                isLoading = false,
                report = PluginReport(
                    currency = "USD",
                    chart = "bar",
                    rows = listOf(
                        PluginReportRow("c1", "Rent", 1200.0, "#6366F1"),
                        PluginReportRow("c2", "Groceries", 480.5, "#10B981"),
                        PluginReportRow("none", null, 90.0, null),
                    ),
                    total = 1770.5,
                    blocks = emptyList(),
                ),
            ),
            onBack = {},
            onSelectPeriod = {},
            onRetry = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PluginReportScreenErrorPreview() {
    SecuroTheme {
        PluginReportScreen(
            uiState = PluginReportUiState(info = PreviewInfo, isLoading = false, error = ReportsError.SERVER_ERROR, errorDetail = "The plugin failed."),
            onBack = {},
            onSelectPeriod = {},
            onRetry = {},
        )
    }
}

/** A code report with one of each block the app draws. */
internal fun previewCodeReport() = PluginReport(
    currency = "USD",
    chart = null,
    rows = emptyList(),
    total = 0.0,
    blocks = listOf(
        ReportBlock.Kpi(null, "Fixed costs", value = 1840.0, ValueFormat.CURRENCY, delta = 4.2, ValueFormat.PERCENT, riseIsGood = false, hint = "Per month"),
        ReportBlock.Chart(
            "Share",
            "donut",
            listOf("Housing", "Utilities", "Insurance"),
            "category",
            listOf(ChartSeries("Costs", PreviewShares, null)),
            ValueFormat.CURRENCY,
            listOf("#6366F1", "#F59E0B", "#10B981"),
        ),
        ReportBlock.Progress(
            "Budgets",
            listOf(ProgressItem("Utilities", value = 340.0, target = 300.0, color = null, hint = null)),
            ValueFormat.CURRENCY,
            overIsBad = true,
        ),
        ReportBlock.Table(
            "Contracts",
            listOf(
                TableColumn("name", "Name", ValueFormat.TEXT, total = false),
                TableColumn("amount", "Amount", ValueFormat.CURRENCY, total = true),
            ),
            listOf(mapOf("name" to "Internet", "amount" to "45"), mapOf("name" to "Phone", "amount" to "25.5")),
        ),
        ReportBlock.Text(null, "Costs rose because of the new insurance."),
        ReportBlock.Unsupported("Heatmap", "heatmap"),
    ),
)
