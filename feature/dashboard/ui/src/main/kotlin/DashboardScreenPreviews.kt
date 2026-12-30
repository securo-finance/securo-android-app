package com.usesecuro.feature.dashboard.ui

import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.budgets.repositoryapi.BudgetSummary
import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import com.usesecuro.feature.dashboard.repositoryapi.MonthTotals
import com.usesecuro.feature.dashboard.repositoryapi.UpcomingTransaction
import com.usesecuro.feature.dashboard.ui.calendar.CalendarPresentation
import com.usesecuro.feature.dashboard.ui.calendar.CalendarUiState
import com.usesecuro.core.ui.calendar.DayMarks
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.dashboard.repositoryapi.BalanceHistory
import com.usesecuro.feature.dashboard.repositoryapi.BaselineDay
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewCurrency = CurrencyCode("USD")

private fun usd(amount: String) = Money(BigDecimal(amount), PreviewCurrency)

private val PreviewMonth = LocalDate(2026, 9, 1)

private val PreviewFlowCurrent = listOf(2600, 2540, 2410, 2380, 2210, 2150, 2090, 1960, 1930, 1870, 1720, 1690, 1610, 1540, 1500, 1390, 1350, 1310)
private val PreviewFlowMedian = listOf(2550, 2480, 2410, 2340, 2270, 2200, 2130, 2060, 1990, 1920, 1850, 1780, 1710, 1640, 1570, 1500, 1430, 1360, 1290, 1220, 1150, 1080, 1010, 940, 870, 800, 730, 660, 590, 520)
private val PreviewFlowLower = listOf(2290, 2225, 2160, 2095, 2030, 1965, 1900, 1835, 1770, 1705, 1640, 1575, 1510, 1445, 1380, 1315, 1250, 1185, 1120, 1055, 990, 925, 860, 795, 730, 665, 600, 535, 470, 405)
private val PreviewFlowUpper = listOf(2730, 2664, 2598, 2532, 2466, 2400, 2334, 2268, 2202, 2136, 2070, 2004, 1938, 1872, 1806, 1740, 1674, 1608, 1542, 1476, 1410, 1344, 1278, 1212, 1146, 1080, 1014, 948, 882, 816)

/** September's change so far (to the 18th) against the median and middle 50% of past months. */
internal val PreviewBalanceFlow: BalanceFlow = BalanceHistory(
    currentChange = List(PreviewFlowMedian.size) { day -> PreviewFlowCurrent.getOrNull(day)?.let { usd(it.toString()) } },
    openingBalance = usd("34000.00"),
    baseline = PreviewFlowMedian.indices.map { day ->
        BaselineDay(
            median = usd(PreviewFlowMedian[day].toString()),
            lowerQuartile = usd(PreviewFlowLower[day].toString()),
            upperQuartile = usd(PreviewFlowUpper[day].toString()),
        )
    },
).toBalanceFlow()!!

/** A realistic month for the Dashboard and its full-screen charts. */
internal val PreviewDashboardPresentation = DashboardPresentation(
    month = PreviewMonth,
    netWorth = usd("48250.75"),
    income = usd("5200.00"),
    expenses = usd("3184.65"),
    incomeChange = 0.04,
    expensesChange = -0.12,
    categories = listOf(
        CategoryShare("Housing", "#6366F1", usd("1450.00"), 0.455),
        CategoryShare("Groceries", "#10B981", usd("612.40"), 0.192),
        CategoryShare("Transport", "#F59E0B", usd("348.25"), 0.109),
        CategoryShare("Dining out", "#EF4444", usd("296.00"), 0.093),
        CategoryShare("Utilities", "#0EA5E9", usd("210.00"), 0.066),
        CategoryShare(null, null, usd("268.00"), 0.085),
    ),
    trend = listOf(
        MonthTotals(LocalDate(2026, 4, 1), usd("4800.00"), usd("3420.10")),
        MonthTotals(LocalDate(2026, 5, 1), usd("4950.00"), usd("3610.55")),
        MonthTotals(LocalDate(2026, 6, 1), usd("5100.00"), usd("3290.00")),
        MonthTotals(LocalDate(2026, 7, 1), usd("4900.00"), usd("3955.20")),
        MonthTotals(LocalDate(2026, 8, 1), usd("5000.00"), usd("3618.90")),
        MonthTotals(PreviewMonth, usd("5200.00"), usd("3184.65")),
    ),
    upcoming = listOf(
        UpcomingTransaction(
            "Rent",
            usd("1450.00"),
            isIncome = false,
            date = LocalDate(2026, 9, 28),
            categoryName = "Housing",
            categoryColor = "#6366F1"
        ),
        UpcomingTransaction(
            "Salary",
            usd("2600.00"),
            isIncome = true,
            date = LocalDate(2026, 9, 30),
            categoryName = "Salary",
            categoryColor = "#10B981"
        ),
        UpcomingTransaction(
            "Streaming",
            usd("15.99"),
            isIncome = false,
            date = LocalDate(2026, 10, 2),
            categoryName = null,
            categoryColor = null
        ),
    ),
    // Every bill still due this month, not only the three listed.
    upcomingTotals = UpcomingTotals(bills = usd("2186.48"), income = usd("2600.00")),
    uncategorizedCount = 3,
    uncategorizedAmount = usd("84.20"),
    fetchedAtEpochMillis = 1_790_000_000_000L,
    balanceFlow = PreviewBalanceFlow,
    summary = SummaryFigures(
        totalBalance = usd("36250.75"),
        assetsValue = usd("12000.00"),
        cashBalance = usd("18400.50"),
        investmentAccounts = usd("5850.25"),
        balanceByCurrency = listOf(
            usd("34100.75"),
            Money(BigDecimal("1830.00"), CurrencyCode("EUR"))
        ),
        owed = OwedLine(net = usd("36370.75"), pending = usd("120.00"), owedToYou = true),
        savingsRate = SavingsRate(percent = 39, tone = Tone.GOOD),
        projectedSpend = usd("3981.00"),
    ),
)

private val PreviewBudgets = BudgetSummary(
    totalBudget = usd("2500.00"),
    totalSpent = usd("1980.40"),
    remaining = usd("519.60"),
    usedFraction = 0.79,
    overCount = 1,
    warningCount = 2,
    budgetCount = 6,
)

private val PreviewCalendarItems = listOf(
    Transaction(
        id = "t1",
        accountId = "a1",
        accountName = "Checking",
        categoryId = "c1",
        categoryName = "Groceries",
        categoryColor = "#10B981",
        description = "Whole Foods",
        categoryIcon = "shopping-cart",
        amount = usd("86.40"),
        type = TransactionType.DEBIT,
        status = TransactionStatus.POSTED,
        source = TransactionSource.MANUAL,
        date = LocalDate(2026, 9, 12),
        listDate = LocalDate(2026, 9, 12),
        notes = null,
        payeeName = null,
        amountInPrimaryCurrency = null,
        isFxEstimate = false,
        transfer = null,
        installment = null,
        attachmentCount = 0,
        isRecurring = false,
        isIgnored = false,
        excludeFromReports = false,
        isShared = false,
        categoryIsNeutral = false,
        syncState = SyncState.SYNCED,
        syncError = null,
    ),
    Transaction(
        id = "t2",
        accountId = "a1",
        accountName = "Checking",
        categoryId = "c2",
        categoryName = "Salary",
        categoryColor = "#6366F1",
        description = "Acme Corp payroll",
        categoryIcon = "briefcase",
        amount = usd("2600.00"),
        type = TransactionType.CREDIT,
        status = TransactionStatus.POSTED,
        source = TransactionSource.MANUAL,
        date = LocalDate(2026, 9, 15),
        listDate = LocalDate(2026, 9, 15),
        notes = null,
        payeeName = "Acme Corp",
        amountInPrimaryCurrency = null,
        isFxEstimate = false,
        transfer = null,
        installment = null,
        attachmentCount = 0,
        isRecurring = true,
        isIgnored = false,
        excludeFromReports = false,
        isShared = false,
        categoryIsNeutral = false,
        syncState = SyncState.SYNCED,
        syncError = null,
    ),
)

/** The month's latest, newest first, as Home lists them. */
internal val PreviewRecentTransactions = PreviewCalendarItems.sortedByDescending { it.date }

private val PreviewCalendar = CalendarUiState(
    month = PreviewMonth,
    presentation = CalendarPresentation(
        month = PreviewMonth,
        marks = mapOf(
            3 to DayMarks(expense = true, income = false),
            8 to DayMarks(expense = true, income = false),
            12 to DayMarks(expense = true, income = false),
            15 to DayMarks(expense = true, income = true),
            21 to DayMarks(expense = false, income = true),
        ),
        items = PreviewCalendarItems,
    ),
    accountNames = mapOf("a1" to "Checking"),
)

/** A loaded month, for the previews here and the screenshot tests (src/screenshotTest). */
@Composable
internal fun DashboardScreenSample() {
    SecuroTheme {
        DashboardScreen(
            uiState = DashboardUiState(
                month = PreviewMonth,
                presentation = PreviewDashboardPresentation,
                budgets = PreviewBudgets,
                recent = PreviewRecentTransactions,
            ),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun DashboardStatsLoadedPreview() {
    DashboardScreenSample()
}

/** Phone, unfolded foldable, tablet and desktop: one column, or two from 840 dp of content. */
@PreviewScreenSizes
@Composable
private fun DashboardFormFactorsPreview() {
    DashboardScreenSample()
}

@PreviewLightDark
@Composable
private fun DashboardStatsLoadingPreview() {
    SecuroTheme {
        DashboardScreen(
            uiState = DashboardUiState(month = PreviewMonth),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun DashboardStatsErrorPreview() {
    SecuroTheme {
        DashboardScreen(
            uiState = DashboardUiState(month = PreviewMonth, error = DashboardError.OFFLINE),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
        )
    }
}

/** The saved copy, after a refresh the server failed: the "Updated" line says so. */
@PreviewLightDark
@Composable
private fun DashboardStatsUpdateFailedPreview() {
    SecuroTheme {
        DashboardScreen(
            uiState = DashboardUiState(
                month = PreviewMonth,
                presentation = PreviewDashboardPresentation,
                updateFailure = DashboardError.SERVER_ERROR,
            ),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun DashboardCalendarLoadedPreview() {
    SecuroTheme {
        DashboardScreen(
            uiState = DashboardUiState(
                month = PreviewMonth,
                presentation = PreviewDashboardPresentation
            ),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
            view = DashboardView.CALENDAR,
            calendar = PreviewCalendar,
        )
    }
}

@PreviewLightDark
@Composable
private fun DashboardCalendarLoadingPreview() {
    SecuroTheme {
        DashboardScreen(
            uiState = DashboardUiState(month = PreviewMonth),
            onSelectMonth = {},
            onRefresh = {},
            onDismissError = {},
            view = DashboardView.CALENDAR,
            calendar = CalendarUiState(month = PreviewMonth),
        )
    }
}
