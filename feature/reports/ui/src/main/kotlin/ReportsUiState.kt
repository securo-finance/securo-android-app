package com.usesecuro.feature.reports.ui

import com.usesecuro.core.common.unit.RATIO_SCALE
import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.Money
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import com.usesecuro.feature.reports.repositoryapi.Report
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.repositoryapi.ReportItem
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.ReportType
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode

/** The screen's tabs. The money map is drawn from the income vs expenses report, like the web. */
internal enum class ReportTab(val type: ReportType) {
    NET_WORTH(ReportType.NET_WORTH),
    INCOME_EXPENSES(ReportType.INCOME_EXPENSES),
    CASH_FLOW(ReportType.CASH_FLOW),
    MONEY_MAP(ReportType.INCOME_EXPENSES),
}

/** The web's presets per report: history for net worth and income, months ahead for cash flow. */
internal enum class RangePreset(val range: ReportRange?) {
    SIX_MONTHS(ReportRange.Months(6)),
    YEAR_TO_DATE(ReportRange.YearToDate),
    ONE_YEAR(ReportRange.Months(12)),
    TWO_YEARS(ReportRange.Months(24)),
    CUSTOM(null),
    NEXT_3_MONTHS(ReportRange.Months(3)),
    NEXT_6_MONTHS(ReportRange.Months(6)),
    NEXT_12_MONTHS(ReportRange.Months(12)),
    LAST_30_DAYS(ReportRange.Days(30)),
    THREE_MONTHS(ReportRange.Months(3)),

    /** Securo 0.16.6: worked out from today when picked (kept as the custom dates). */
    THIS_MONTH(null),
    LAST_MONTH(null),
    ;

    companion object {
        fun forType(type: ReportType): List<RangePreset> = when (type) {
            ReportType.CASH_FLOW -> listOf(NEXT_3_MONTHS, NEXT_6_MONTHS, NEXT_12_MONTHS)
            else -> listOf(
                THIS_MONTH,
                LAST_MONTH,
                SIX_MONTHS,
                YEAR_TO_DATE,
                ONE_YEAR,
                TWO_YEARS,
                CUSTOM
            )
        }

        /** The money map has its own short ranges and no custom one. */
        fun forTab(tab: ReportTab): List<RangePreset> =
            if (tab == ReportTab.MONEY_MAP) listOf(
                THIS_MONTH,
                LAST_MONTH,
                LAST_30_DAYS,
                THREE_MONTHS,
                SIX_MONTHS,
                YEAR_TO_DATE,
                ONE_YEAR
            ) else forType(tab.type)

        fun default(type: ReportType): RangePreset =
            if (type == ReportType.CASH_FLOW) NEXT_6_MONTHS else ONE_YEAR
    }
}

internal fun intervalsFor(type: ReportType): List<ReportInterval> =
    if (type == ReportType.CASH_FLOW) listOf(
        ReportInterval.DAILY,
        ReportInterval.WEEKLY,
        ReportInterval.MONTHLY
    ) else ReportInterval.entries

/** What the composition card of each report shows. [NET]: cash flow's income and expenses together. */
internal enum class CompositionView { ASSETS, LIABILITIES, EXPENSES, INCOME, NET }

/** The composition card's views per report, in the web's order. */
internal fun compositionViewsFor(type: ReportType): List<CompositionView> = when (type) {
    ReportType.NET_WORTH -> listOf(CompositionView.ASSETS, CompositionView.LIABILITIES)
    ReportType.INCOME_EXPENSES -> listOf(CompositionView.EXPENSES, CompositionView.INCOME)
    ReportType.CASH_FLOW -> listOf(
        CompositionView.NET,
        CompositionView.INCOME,
        CompositionView.EXPENSES
    )
}

internal data class ReportsUiState(
    val tab: ReportTab = ReportTab.NET_WORTH,
    val type: ReportType = tab.type,
    val preset: RangePreset = RangePreset.ONE_YEAR,
    val customFrom: LocalDate? = null,
    val customTo: LocalDate? = null,
    /** The dates the report covers, for the period arrows; `null` for cash flow (it looks ahead). */
    val period: Period? = null,
    /** The window can step forward: it doesn't end today yet. */
    val canStepForward: Boolean = false,
    /** What the year picker offers, newest first. */
    val years: List<Int> = emptyList(),
    val interval: ReportInterval = ReportInterval.MONTHLY,
    val includeEstimate: Boolean = false,
    val compositionView: CompositionView = CompositionView.ASSETS,
    val presentation: ReportPresentation? = null,
    /**
     * [presentation] is the tab's previous report, kept on screen (dimmed) while the one for the
     * new filters downloads, instead of a blank shimmer.
     */
    val isShowingPrevious: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: ReportsError? = null,
    /** Which accounts the reports cover (every tab). */
    val filter: ReportFilter = ReportFilter.All,
    /** The chosen collection has nothing for this tab's report: there is nothing to ask for. */
    val isFilterEmpty: Boolean = false,
    val filterChoices: FilterChoices = FilterChoices(),
)

/** What the filter sheet offers: accounts, then the collections (`null` when they couldn't be read). */
@Immutable
internal data class FilterChoices(
    val accounts: List<FilterAccount> = emptyList(),
    val collections: List<AccountCollection>? = emptyList(),
)

/** A report shaped for the screen, computed once per download, off the main thread. */
@Immutable
internal data class ReportPresentation(
    val report: Report,
    val primaryValue: Money,
    val changeAmount: Money,
    val changePercent: Double?,
    /** Summary breakdowns worth showing (non-zero, without totals repeated by the hero). */
    val breakdowns: List<Pair<ReportItem, Money>>,
    /** Chart labels, one per point. */
    val labels: List<String>,
    val values: FloatArray,
    /** Income vs expenses: columns; cash flow: inflow and outflow columns. */
    val firstSeries: FloatArray,
    val secondSeries: FloatArray,
    /**
     * Net worth only: accounts, assets and liabilities per point, in [EvolutionKeys] order, for the
     * stacked evolution chart. Liabilities are negative so they stack below zero, like the web.
     */
    val evolution: List<FloatArray>,
    /** Cash flow: index of the first forecast point, or -1. */
    val forecastIndex: Int,
    /** Composition items by view, largest first. */
    val composition: Map<CompositionView, List<CompositionShare>>,
    /** Income vs expenses: category sparklines by view (expenses, income), largest first, "Other" last. */
    val categoryTrends: Map<CompositionView, List<CategoryTrendRow>> = emptyMap(),
    /** Cash flow: the inner ring of the net view (expected income and expenses) and the net amount. */
    val cashFlowNet: CashFlowNet? = null,
    /** Income vs expenses: the money map (Sankey), or `null` with nothing to show. */
    val moneyMap: MoneyMap? = null,
    /** Cash flow: the projection's lowest point and the day the balance runs out (Securo 0.16.4+). */
    val runway: RunwayLine? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ReportPresentation

        if (changePercent != other.changePercent) return false
        if (forecastIndex != other.forecastIndex) return false
        if (report != other.report) return false
        if (primaryValue != other.primaryValue) return false
        if (changeAmount != other.changeAmount) return false
        if (breakdowns != other.breakdowns) return false
        if (labels != other.labels) return false
        if (!values.contentEquals(other.values)) return false
        if (!firstSeries.contentEquals(other.firstSeries)) return false
        if (!secondSeries.contentEquals(other.secondSeries)) return false
        if (evolution != other.evolution) return false
        if (composition != other.composition) return false
        if (categoryTrends != other.categoryTrends) return false
        if (cashFlowNet != other.cashFlowNet) return false
        if (moneyMap != other.moneyMap) return false
        if (runway != other.runway) return false

        return true
    }

    override fun hashCode(): Int {
        var result = changePercent?.hashCode() ?: 0
        result = 31 * result + forecastIndex
        result = 31 * result + report.hashCode()
        result = 31 * result + primaryValue.hashCode()
        result = 31 * result + changeAmount.hashCode()
        result = 31 * result + breakdowns.hashCode()
        result = 31 * result + labels.hashCode()
        result = 31 * result + values.contentHashCode()
        result = 31 * result + firstSeries.contentHashCode()
        result = 31 * result + secondSeries.contentHashCode()
        result = 31 * result + evolution.hashCode()
        result = 31 * result + composition.hashCode()
        result = 31 * result + categoryTrends.hashCode()
        result = 31 * result + (cashFlowNet?.hashCode() ?: 0)
        result = 31 * result + (moneyMap?.hashCode() ?: 0)
        result = 31 * result + (runway?.hashCode() ?: 0)
        return result
    }
}

/**
 * The money map's columns: income sources (plus a deficit) flow through the period into expenses,
 * investments (plus a surplus). Both columns add up to [total].
 */
@Immutable
internal data class MoneyMap(
    val sources: List<MoneyMapNode>,
    val targets: List<MoneyMapNode>,
    val total: Money
)

@Immutable
internal data class MoneyMapNode(
    val key: String,
    val label: String,
    val kind: MoneyMapKind,
    val amount: Money
)

internal enum class MoneyMapKind { INCOME, EXPENSE, INVESTMENT, NEUTRAL, SURPLUS, DEFICIT }

/** Like the web: past this many categories per group, the smallest are folded into "Other". */
internal const val MoneyMapMaxNodes = 9

/**
 * [runsOutOn] is set only when the projected balance goes below zero. [alreadyNegative]: it already
 * is today, so there is no day ahead to name.
 */
@Immutable
internal data class RunwayLine(
    val lowest: Money,
    val lowestOn: LocalDate,
    val runsOutOn: LocalDate?,
    val alreadyNegative: Boolean,
)

/**
 * Like the web: Securo reports today as the run-out day when the balance is already below zero,
 * which says something different from "it will run out on …".
 */
internal fun isAlreadyNegative(runsOutOn: LocalDate?, today: LocalDate): Boolean =
    runsOutOn != null && runsOutOn <= today

@Immutable
internal data class CashFlowNet(val flows: List<CompositionShare>, val net: Money)

@Immutable
internal data class CategoryTrendRow(
    val key: String,
    val label: String,
    val color: String,
    val total: Money,
    val values: FloatArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CategoryTrendRow

        if (key != other.key) return false
        if (label != other.label) return false
        if (color != other.color) return false
        if (total != other.total) return false
        if (!values.contentEquals(other.values)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = key.hashCode()
        result = 31 * result + label.hashCode()
        result = 31 * result + color.hashCode()
        result = 31 * result + total.hashCode()
        result = 31 * result + values.contentHashCode()
        return result
    }
}

@Immutable
internal data class CompositionShare(val item: ReportItem, val amount: Money, val share: Double)

/** The net worth evolution's stacked series, bottom to top. */
internal val EvolutionKeys = listOf("accounts", "assets", "liabilities")

/** [today] decides whether the cash flow balance is already negative. */
internal fun Report.toPresentation(labels: List<String>, today: LocalDate): ReportPresentation {
    fun money(value: BigDecimal) = Money(value.setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency)
    val (firstKey, secondKey) = when (query.type) {
        ReportType.NET_WORTH -> "assets" to "liabilities"
        ReportType.INCOME_EXPENSES -> "income" to "expenses"
        ReportType.CASH_FLOW -> "inflow" to "outflow"
    }
    val hidden = setOf("netIncome", "startingBalance", "endingBalance")
    return ReportPresentation(
        report = this,
        primaryValue = money(primaryValue),
        changeAmount = money(changeAmount),
        changePercent = changePercent,
        breakdowns = breakdowns.filter { it.key !in hidden && it.value.signum() != 0 }
            .map { it to money(it.value) },
        labels = labels,
        values = FloatArray(points.size) { points[it].value.toFloat() },
        firstSeries = FloatArray(points.size) {
            points[it].breakdowns[firstKey]?.abs()?.toFloat() ?: 0f
        },
        secondSeries = FloatArray(points.size) {
            points[it].breakdowns[secondKey]?.abs()?.toFloat() ?: 0f
        },
        evolution = if (query.type == ReportType.NET_WORTH) {
            EvolutionKeys.map { key ->
                FloatArray(points.size) { i ->
                    val value = points[i].breakdowns[key] ?: BigDecimal.ZERO
                    (if (key == LIABILITIES_KEY) value.abs().negate() else value).toFloat()
                }
            }
        } else {
            emptyList()
        },
        forecastIndex = forecastStartLabel?.let { start -> points.indexOfFirst { it.label >= start } }
            ?: -1,
        composition = CompositionView.entries.associateWith { view -> compositionFor(view).shares(::money) },
        categoryTrends = listOf(
            CompositionView.EXPENSES,
            CompositionView.INCOME
        ).associateWith { view ->
            val group = if (view == CompositionView.EXPENSES) "expenses" else "income"
            categoryTrends.filter { it.group == group && it.total.signum() != 0 }.map { trend ->
                CategoryTrendRow(
                    key = trend.key,
                    label = trend.label,
                    color = trend.color,
                    total = money(trend.total.abs()),
                    values = FloatArray(trend.values.size) { trend.values[it].abs().toFloat() },
                )
            }
        }.filterValues { it.isNotEmpty() },
        cashFlowNet = if (query.type == ReportType.CASH_FLOW) cashFlowNet(::money) else null,
        moneyMap = if (query.type == ReportType.INCOME_EXPENSES) moneyMap(::money) else null,
        runway = runway?.takeIf { query.type == ReportType.CASH_FLOW }
            ?.let {
                RunwayLine(
                    money(it.lowestBalance),
                    it.lowestOn,
                    it.runsOutOn,
                    alreadyNegative = isAlreadyNegative(it.runsOutOn, today),
                )
            },
    )
}

private fun Report.moneyMap(money: (BigDecimal) -> Money): MoneyMap? {
    fun group(group: String, kind: MoneyMapKind): List<Pair<MoneyMapNode, BigDecimal>> {
        val items = composition.filter { it.group == group && it.value.signum() != 0 }
            .sortedByDescending { it.value.abs() }

        fun node(key: String, label: String, value: BigDecimal, nodeKind: MoneyMapKind) =
            MoneyMapNode(key, label, nodeKind, money(value)) to value

        val kept = items.take(MoneyMapMaxNodes).map {
            node(
                it.key,
                it.label,
                it.value.abs(),
                if (it.key == "uncategorized") MoneyMapKind.NEUTRAL else kind
            )
        }
        val rest = items.drop(MoneyMapMaxNodes)
            .fold(BigDecimal.ZERO) { sum, item -> sum + item.value.abs() }
        return if (rest.signum() == 0) kept else kept + node(
            "other",
            "Other",
            rest,
            MoneyMapKind.NEUTRAL
        )
    }

    val income = group("income", MoneyMapKind.INCOME)
    val expenses = group("expenses", MoneyMapKind.EXPENSE)
    val investments = group("investments", MoneyMapKind.INVESTMENT)
    fun List<Pair<MoneyMapNode, BigDecimal>>.total() =
        fold(BigDecimal.ZERO) { sum, (_, value) -> sum + value }

    val incomeTotal = income.total()
    if (incomeTotal.signum() == 0 && expenses.isEmpty() && investments.isEmpty()) return null
    val net = incomeTotal - expenses.total() - investments.total()
    val sources = income.map { it.first } +
            listOfNotNull(
                if (net.signum() < 0) MoneyMapNode(
                    "deficit",
                    "Deficit",
                    MoneyMapKind.DEFICIT,
                    money(net.abs())
                ) else null
            )
    val targets = (expenses + investments).map { it.first } +
            listOfNotNull(
                if (net.signum() > 0) MoneyMapNode(
                    "surplus",
                    "Surplus",
                    MoneyMapKind.SURPLUS,
                    money(net)
                ) else null
            )
    return MoneyMap(
        sources,
        targets,
        money(incomeTotal + if (net.signum() < 0) net.abs() else BigDecimal.ZERO)
    )
}

private fun Report.cashFlowNet(money: (BigDecimal) -> Money): CashFlowNet {
    val flows = breakdowns.filter { it.key == "projectedIncome" || it.key == "projectedExpenses" }
    val income = flows.firstOrNull { it.key == "projectedIncome" }?.value?.abs() ?: BigDecimal.ZERO
    val expenses =
        flows.firstOrNull { it.key == "projectedExpenses" }?.value?.abs() ?: BigDecimal.ZERO
    return CashFlowNet(
        flows.filter { it.value.signum() != 0 }.shares(money),
        money(income - expenses)
    )
}

private fun Report.compositionFor(view: CompositionView): List<ReportItem> {
    val groups = when (view) {
        CompositionView.ASSETS -> setOf("accounts", "assets")
        CompositionView.LIABILITIES -> setOf("liabilities")
        CompositionView.EXPENSES -> setOf("expenses")
        CompositionView.INCOME -> setOf("income")
        CompositionView.NET -> setOf("income", "expenses")
    }
    return composition.filter { it.group in groups && it.value.signum() != 0 }
}

private fun List<ReportItem>.shares(money: (BigDecimal) -> Money): List<CompositionShare> {
    val total = sumOf { it.value.abs() }
    if (total.signum() == 0) return emptyList()
    return sortedByDescending { it.value.abs() }.map {
        CompositionShare(
            it,
            money(it.value.abs()),
            it.value.abs().divide(total, RATIO_SCALE, RoundingMode.HALF_EVEN).toDouble()
        )
    }
}

/** The net worth breakdown's liabilities band: drawn below zero, listed as a positive amount. */
internal const val LIABILITIES_KEY = "liabilities"
