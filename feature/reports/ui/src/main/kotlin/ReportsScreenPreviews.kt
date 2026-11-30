package com.usesecuro.feature.reports.ui

import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import com.usesecuro.feature.reports.repositoryapi.CashFlowRunway
import com.usesecuro.feature.reports.repositoryapi.CategoryTrend
import com.usesecuro.feature.reports.repositoryapi.Report
import com.usesecuro.feature.reports.repositoryapi.ReportItem
import com.usesecuro.feature.reports.repositoryapi.ReportPoint
import com.usesecuro.feature.reports.repositoryapi.ReportQuery
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.ReportType
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewCurrency = CurrencyCode("USD")

private const val PreviewFetchedAt = 1_790_000_000_000L

/** Before the cash flow preview runs out, so it names the day. */
private val PreviewToday = LocalDate(2026, 9, 26)

private val PreviewMonth = LocalDate(2026, 9, 1)

private val PreviewLabels = listOf("Apr", "May", "Jun", "Jul", "Aug", "Sep")

private val PreviewNetWorthReport = Report(
    query = ReportQuery(type = ReportType.NET_WORTH, range = ReportRange.Months(6)),
    currency = PreviewCurrency,
    primaryValue = BigDecimal("48250.75"),
    changeAmount = BigDecimal("3120.40"),
    changePercent = 6.9,
    breakdowns = listOf(
        ReportItem("accounts", "Accounts", BigDecimal("21400.00"), "#3B82F6"),
        ReportItem("assets", "Assets", BigDecimal("31850.75"), "#10B981"),
        ReportItem("liabilities", "Liabilities", BigDecimal("-5000.00"), "#F43F5E"),
    ),
    points = listOf(
        ReportPoint(
            "2026-04",
            BigDecimal("45130.35"),
            mapOf(
                "accounts" to BigDecimal("19800"),
                "assets" to BigDecimal("30830.35"),
                "liabilities" to BigDecimal("-5500")
            )
        ),
        ReportPoint(
            "2026-05",
            BigDecimal("45900.10"),
            mapOf(
                "accounts" to BigDecimal("20100"),
                "assets" to BigDecimal("31200.10"),
                "liabilities" to BigDecimal("-5400")
            )
        ),
        ReportPoint(
            "2026-06",
            BigDecimal("46310.00"),
            mapOf(
                "accounts" to BigDecimal("20500"),
                "assets" to BigDecimal("31110.00"),
                "liabilities" to BigDecimal("-5300")
            )
        ),
        ReportPoint(
            "2026-07",
            BigDecimal("47020.55"),
            mapOf(
                "accounts" to BigDecimal("20900"),
                "assets" to BigDecimal("31320.55"),
                "liabilities" to BigDecimal("-5200")
            )
        ),
        ReportPoint(
            "2026-08",
            BigDecimal("47680.20"),
            mapOf(
                "accounts" to BigDecimal("21150"),
                "assets" to BigDecimal("31630.20"),
                "liabilities" to BigDecimal("-5100")
            )
        ),
        ReportPoint(
            "2026-09",
            BigDecimal("48250.75"),
            mapOf(
                "accounts" to BigDecimal("21400"),
                "assets" to BigDecimal("31850.75"),
                "liabilities" to BigDecimal("-5000")
            )
        ),
    ),
    composition = listOf(
        ReportItem("checking", "Checking", BigDecimal("8400.00"), "#3B82F6", group = "accounts"),
        ReportItem("savings", "Savings", BigDecimal("13000.00"), "#6366F1", group = "accounts"),
        ReportItem("index-fund", "Index fund", BigDecimal("24850.75"), "#10B981", group = "assets"),
        ReportItem("car", "Car", BigDecimal("7000.00"), "#F59E0B", group = "assets"),
        ReportItem(
            "credit-card",
            "Credit card",
            BigDecimal("-5000.00"),
            "#F43F5E",
            group = "liabilities"
        ),
    ),
    forecastStartLabel = null,
    fetchedAtEpochMillis = PreviewFetchedAt,
)

private val PreviewIncomeExpensesReport = Report(
    query = ReportQuery(type = ReportType.INCOME_EXPENSES, range = ReportRange.Months(6)),
    currency = PreviewCurrency,
    primaryValue = BigDecimal("1840.00"),
    changeAmount = BigDecimal("260.00"),
    changePercent = 16.4,
    breakdowns = listOf(
        ReportItem("income", "Income", BigDecimal("5400.00"), "#10B981"),
        ReportItem("expenses", "Expenses", BigDecimal("-3560.00"), "#F43F5E"),
    ),
    points = listOf(
        ReportPoint(
            "2026-04",
            BigDecimal("1500"),
            mapOf("income" to BigDecimal("5200"), "expenses" to BigDecimal("-3700"))
        ),
        ReportPoint(
            "2026-05",
            BigDecimal("1620"),
            mapOf("income" to BigDecimal("5200"), "expenses" to BigDecimal("-3580"))
        ),
        ReportPoint(
            "2026-06",
            BigDecimal("1180"),
            mapOf("income" to BigDecimal("5200"), "expenses" to BigDecimal("-4020"))
        ),
        ReportPoint(
            "2026-07",
            BigDecimal("1710"),
            mapOf("income" to BigDecimal("5400"), "expenses" to BigDecimal("-3690"))
        ),
        ReportPoint(
            "2026-08",
            BigDecimal("1580"),
            mapOf("income" to BigDecimal("5400"), "expenses" to BigDecimal("-3820"))
        ),
        ReportPoint(
            "2026-09",
            BigDecimal("1840"),
            mapOf("income" to BigDecimal("5400"), "expenses" to BigDecimal("-3560"))
        ),
    ),
    composition = listOf(
        ReportItem("salary", "Salary", BigDecimal("5000.00"), "#10B981", group = "income"),
        ReportItem("freelance", "Freelance", BigDecimal("400.00"), "#14B8A6", group = "income"),
        ReportItem("housing", "Housing", BigDecimal("-1800.00"), "#6366F1", group = "expenses"),
        ReportItem("groceries", "Groceries", BigDecimal("-720.00"), "#F59E0B", group = "expenses"),
        ReportItem("transport", "Transport", BigDecimal("-410.00"), "#3B82F6", group = "expenses"),
        ReportItem("dining", "Dining out", BigDecimal("-630.00"), "#F43F5E", group = "expenses"),
    ),
    forecastStartLabel = null,
    fetchedAtEpochMillis = PreviewFetchedAt,
    categoryTrends = listOf(
        CategoryTrend(
            key = "housing",
            label = "Housing",
            color = "#6366F1",
            total = BigDecimal("10800"),
            group = "expenses",
            values = listOf("1800", "1800", "1800", "1800", "1800", "1800").map { BigDecimal(it) },
        ),
        CategoryTrend(
            key = "groceries",
            label = "Groceries",
            color = "#F59E0B",
            total = BigDecimal("4310"),
            group = "expenses",
            values = listOf("690", "740", "760", "700", "700", "720").map { BigDecimal(it) },
        ),
        CategoryTrend(
            key = "dining",
            label = "Dining out",
            color = "#F43F5E",
            total = BigDecimal("3580"),
            group = "expenses",
            values = listOf("540", "520", "880", "590", "420", "630").map { BigDecimal(it) },
        ),
    ),
)

private val PreviewCashFlowReport = Report(
    query = ReportQuery(type = ReportType.CASH_FLOW, range = ReportRange.Months(6)),
    currency = PreviewCurrency,
    primaryValue = BigDecimal("-240.00"),
    changeAmount = BigDecimal("-2640.00"),
    changePercent = -110.0,
    breakdowns = listOf(
        ReportItem("projectedIncome", "Projected Income", BigDecimal("10800.00"), "#10B981"),
        ReportItem("projectedExpenses", "Projected Expenses", BigDecimal("13440.00"), "#F43F5E"),
    ),
    points = listOf(
        ReportPoint(
            "2026-09",
            BigDecimal("2400"),
            mapOf("inflow" to BigDecimal("5400"), "outflow" to BigDecimal("4900"))
        ),
        ReportPoint(
            "2026-10",
            BigDecimal("1500"),
            mapOf("inflow" to BigDecimal("1800"), "outflow" to BigDecimal("2700"))
        ),
        ReportPoint(
            "2026-11",
            BigDecimal("620"),
            mapOf("inflow" to BigDecimal("1800"), "outflow" to BigDecimal("2680"))
        ),
        ReportPoint(
            "2026-12",
            BigDecimal("-240"),
            mapOf("inflow" to BigDecimal("1800"), "outflow" to BigDecimal("2660"))
        ),
    ),
    composition = emptyList(),
    forecastStartLabel = "2026-10",
    fetchedAtEpochMillis = PreviewFetchedAt,
    runway = CashFlowRunway(
        BigDecimal("-310.00"),
        LocalDate(2026, 12, 18),
        runsOutOn = LocalDate(2026, 12, 4)
    ),
)

private val PreviewEmptyReport = PreviewNetWorthReport.copy(
    points = emptyList(),
    composition = emptyList(),
    breakdowns = emptyList()
)

@Composable
private fun ReportsPreviewContent(uiState: ReportsUiState) {
    ReportsScreen(
        uiState = uiState,
        onSelectTab = {},
        onSelectPreset = {},
        onSelectCustomRange = { _, _ -> },
        onSelectInterval = {},
        onIncludeEstimate = {},
        onSelectCompositionView = {},
        onApplyFilter = { _, _ -> },
        onRefresh = {},
        onDismissError = {},
        onBack = {},
    )
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ReportsScreenNetWorthPreview() {
    SecuroTheme {
        ReportsPreviewContent(
            ReportsUiState(
                tab = ReportTab.NET_WORTH,
                preset = RangePreset.SIX_MONTHS,
                compositionView = CompositionView.ASSETS,
                presentation = PreviewNetWorthReport.toPresentation(PreviewLabels, PreviewToday),
            ),
        )
    }
}

/** The income vs expenses report, for the previews here and the screenshot tests (src/screenshotTest). */
@Composable
internal fun ReportsScreenSample() {
    SecuroTheme {
        ReportsPreviewContent(
            ReportsUiState(
                tab = ReportTab.INCOME_EXPENSES,
                preset = RangePreset.SIX_MONTHS,
                compositionView = CompositionView.EXPENSES,
                presentation = PreviewIncomeExpensesReport.toPresentation(PreviewLabels, PreviewToday),
                // Narrowed to two accounts: the chip says so.
                filter = ReportFilter.Accounts(setOf("a1", "a2")),
            ),
        )
    }
}

@PreviewLightDark
@Composable
private fun ReportsScreenIncomeExpensesPreview() {
    ReportsScreenSample()
}

/** Phone, unfolded foldable, tablet and desktop. */
@PreviewScreenSizes
@Composable
private fun ReportsFormFactorsPreview() {
    ReportsScreenSample()
}

/** Cash flow whose projection goes below zero: the lowest point and the day the balance runs out. */
@PreviewLightDark
@Composable
private fun ReportsScreenCashFlowPreview() {
    SecuroTheme {
        ReportsPreviewContent(
            ReportsUiState(
                tab = ReportTab.CASH_FLOW,
                preset = RangePreset.NEXT_6_MONTHS,
                compositionView = CompositionView.NET,
                presentation = PreviewCashFlowReport.toPresentation(
                    listOf(
                        "Sep",
                        "Oct",
                        "Nov",
                        "Dec"
                    ),
                    PreviewToday,
                ),
            ),
        )
    }
}

@PreviewLightDark
@Composable
private fun ReportsScreenMoneyMapPreview() {
    SecuroTheme {
        ReportsPreviewContent(
            ReportsUiState(
                tab = ReportTab.MONEY_MAP,
                preset = RangePreset.SIX_MONTHS,
                compositionView = CompositionView.EXPENSES,
                presentation = PreviewIncomeExpensesReport.toPresentation(PreviewLabels, PreviewToday),
            ),
        )
    }
}

@PreviewLightDark
@Composable
private fun ReportsScreenEmptyPreview() {
    SecuroTheme {
        ReportsPreviewContent(
            ReportsUiState(
                presentation = PreviewEmptyReport.toPresentation(
                    emptyList(),
                    PreviewToday,
                )
            )
        )
    }
}

@PreviewLightDark
@Composable
private fun ReportsScreenLoadingPreview() {
    SecuroTheme { ReportsPreviewContent(ReportsUiState()) }
}

/** A collection of wallets only, on a report that takes accounts alone. */
@PreviewLightDark
@Composable
private fun ReportsScreenFilterEmptyPreview() {
    SecuroTheme {
        ReportsPreviewContent(
            ReportsUiState(
                tab = ReportTab.CASH_FLOW,
                preset = RangePreset.NEXT_6_MONTHS,
                filter = ReportFilter.Collection(
                    AccountCollection(
                        "c1",
                        "Investments",
                        "#8B5CF6",
                        emptySet(),
                        setOf("w1")
                    )
                ),
                isFilterEmpty = true,
            ),
        )
    }
}

@PreviewLightDark
@Composable
private fun ReportsScreenErrorPreview() {
    SecuroTheme { ReportsPreviewContent(ReportsUiState(error = ReportsError.OFFLINE)) }
}
