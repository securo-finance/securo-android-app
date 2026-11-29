package com.usesecuro.feature.dashboard.ui

import androidx.compose.ui.text.style.TextAlign
import com.usesecuro.core.ui.format.percentColumnWidth
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.BadgeSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.ColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.LineComponent
import com.usesecuro.core.charts.common.component.rememberAxisLabelComponent
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.charts.pie.PieChart
import com.usesecuro.core.charts.pie.PieChartHost
import com.usesecuro.core.charts.pie.PieChartModel
import com.usesecuro.core.charts.pie.PieSize
import com.usesecuro.core.charts.pie.rememberPieChart
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.ChartMoneyText
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.progress.LimitProgressBar
import com.usesecuro.core.ui.progress.ProgressBar
import com.usesecuro.feature.budgets.repositoryapi.BudgetSummary
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.toJavaLocalDate

/*
 * The dashboard's charts, built on :core:charts (a Vico-style engine). Only the spending donut
 * reacts to taps (a slice, or the full-screen chart); the income vs expenses columns only display.
 */

private val TrendLabelsKey = ExtraStore.Key<List<String>>()

@Composable
internal fun SpendingCard(p: DashboardPresentation, onOpenChart: ((slice: Int?) -> Unit)? = null) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    DashboardCard(
        title = R.string.feature_dashboard_ui_spending_by_category,
        onExpand = onOpenChart?.let { open -> { open(null) } },
    ) {
        if (p.categories.isEmpty()) {
            Text(
                stringResource(R.string.feature_dashboard_ui_no_spending),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val colors = rememberCategoryColors(p)
            val otherLabel = stringResource(R.string.feature_dashboard_ui_other)
            // A slice or legend row opens the full screen with it picked; without a destination
            // (previews) it's picked here instead.
            var selected by remember(p.categories) { mutableIntStateOf(NO_SLICE) }
            val toggle = { index: Int ->
                if (onOpenChart != null) {
                    onOpenChart(index)
                } else {
                    selected = if (selected == index) NO_SLICE else index
                }
            }

            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                SpendingDonut(
                    p,
                    colors,
                    selected,
                    toggle,
                    Modifier.size(dims.chart.donutMedium)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                p.categories.forEachIndexed { index, share ->
                    val isSelected = index == selected
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(dims.corner.mediumLarge))
                            .background(if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                            .clickable { toggle(index) }
                            .semantics { this.selected = isSelected }
                            .padding(horizontal = dims.spacing.s, vertical = dims.spacing.s),
                        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                        ) {
                            Dot(colors[index])
                            Text(
                                share.name ?: otherLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            // The amount, then its share in one end column (Reports' composition too).
                            MoneyText(share.total, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                formatPercent(share.share, locale),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.widthIn(min = percentColumnWidth(MaterialTheme.typography.bodyMedium)),
                            )
                        }
                        ProgressBar(
                            fraction = share.share.toFloat(),
                            color = colors[index],
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(dims.bar.thin),
                        )
                    }
                }
            }
        }
    }
}

/** Each category's color, from Securo; "Other" and colorless ones in the outline color. */
@Composable
internal fun rememberCategoryColors(p: DashboardPresentation): List<Color> {
    val otherColor = MaterialTheme.colorScheme.outline
    return remember(p.categories, otherColor) {
        p.categories.map {
            parseColor(it.color) ?: otherColor
        }
    }
}

/**
 * The spending donut: the tapped slice (or the total) in the middle. [large] is the full-screen
 * version, with bigger text in the middle.
 */
@Composable
internal fun SpendingDonut(
    p: DashboardPresentation,
    colors: List<Color>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val otherLabel = stringResource(R.string.feature_dashboard_ui_other)
    val hideAmounts = LocalHideAmounts.current
    val pie = rememberPieChart(
        sliceProvider = remember(colors) {
            PieChart.SliceProvider.series(colors.map { PieChart.Slice(Fill(it)) })
        },
        spacing = dims.chart.sliceGapWide,
        innerSize = remember { PieSize.Inner.fraction(DONUT_HOLE) },
    )
    val model = remember(p.categories) {
        PieChartModel(FloatArray(p.categories.size) { p.categories[it].share.toFloat() })
    }
    val description = p.categories.joinToString { share ->
        "${share.name ?: otherLabel} ${
            formatPercent(
                share.share,
                locale
            )
        }" + if (hideAmounts) "" else " ${share.total.format(locale)}"
    }
    PieChartHost(
        chart = pie,
        model = model,
        modifier = modifier.semantics { contentDescription = description },
        selectedIndex = selected,
        onSliceClick = onSelect,
    ) {
        // The middle shows the tapped slice, or the total.
        val share = p.categories.getOrNull(selected)
        Column(
            Modifier
                .widthIn(max = if (large) dims.chart.centerLabelLarge else dims.chart.centerLabel),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = share?.let { it.name ?: otherLabel }
                    ?: stringResource(R.string.feature_dashboard_ui_total),
                style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ChartMoneyText(
                share?.total ?: p.spendingTotal,
                style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium
            )
            if (share != null) {
                Text(
                    formatPercent(share.share, locale),
                    style = if (large) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                    color = colors[selected],
                )
            }
        }
    }
}

@Composable
internal fun TrendCard(p: DashboardPresentation, onExpand: (() -> Unit)? = null) {
    val dims = MaterialTheme.dims
    DashboardCard(title = R.string.feature_dashboard_ui_trend, onExpand = onExpand) {
        TrendColumnChart(
            p, Modifier
                .fillMaxWidth()
                .height(dims.chart.heightMedium)
        )
        TrendLegend()
        // Securo's trend adds pending and future-dated rows to the current month, while the
        // summary's income and expenses count only posted ones: say so, or the two disagree.
        Text(
            stringResource(R.string.feature_dashboard_ui_trend_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Income and expenses of the last months, side by side; display only (no tap tooltip). */
@Composable
internal fun TrendColumnChart(p: DashboardPresentation, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val income = SecuroTheme.extendedColors.income
    val expense = SecuroTheme.extendedColors.expense
    val hideAmounts = LocalHideAmounts.current
    val columns = remember(income, expense) {
        val shape =
            RoundedCornerShape(topStart = dims.corner.extraSmall, topEnd = dims.corner.extraSmall)
        ColumnCartesianLayer.ColumnProvider.series(
            LineComponent(Fill(income), thickness = dims.chart.columnMedium, shape = shape),
            LineComponent(Fill(expense), thickness = dims.chart.columnMedium, shape = shape),
        )
    }
    val axisLabel = rememberAxisLabelComponent()
    val columnChart = rememberCartesianChart(
        rememberColumnCartesianLayer(
            columnProvider = columns,
            columnCollectionSpacing = dims.chart.groupGapWide,
            mergeMode = remember { ColumnCartesianLayer.MergeMode.Grouped(columnSpacing = dims.chart.columnGapWide) },
        ),
        startAxis = VerticalAxis.rememberStart(
            label = axisLabel.takeUnless { hideAmounts },
            valueFormatter = remember(
                p.netWorth.currency,
                locale
            ) { compactAmountFormatter(p.netWorth.currency, locale) },
            itemPlacer = remember { VerticalAxis.ItemPlacer.count(VALUE_AXIS_TICKS) },
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            valueFormatter = remember {
                CartesianValueFormatter { context, value ->
                    context.extraStore[TrendLabelsKey].getOrElse(
                        value.toInt()
                    ) { "" }
                }
            },
        ),
    )
    val description = if (hideAmounts) {
        stringResource(R.string.feature_dashboard_ui_trend_chart_hidden)
    } else {
        p.trend.joinToString {
            "${
                it.month.toJavaLocalDate().month.getDisplayName(
                    TextStyle.FULL_STANDALONE,
                    locale
                )
            }: +${it.income.format(locale)} −${it.expenses.format(locale)}"
        }
    }
    val model = remember(p.trend, locale) {
        CartesianChartModel(
            listOf(
                ColumnCartesianLayerModel.build {
                    series(p.trend.map { it.income.amount })
                    series(p.trend.map { it.expenses.amount })
                },
            ),
            MutableExtraStore().apply {
                this[TrendLabelsKey] = p.trend.map {
                    it.month.toJavaLocalDate().month.getDisplayName(
                        TextStyle.SHORT_STANDALONE,
                        locale
                    )
                }
            },
        )
    }
    CartesianChartHost(
        chart = columnChart,
        model = model,
        modifier = modifier.semantics { contentDescription = description },
    )
}

@Composable
internal fun TrendLegend() {
    val dims = MaterialTheme.dims
    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
        LegendItem(SecuroTheme.extendedColors.income, R.string.feature_dashboard_ui_income)
        LegendItem(SecuroTheme.extendedColors.expense, R.string.feature_dashboard_ui_expenses)
    }
}

/** Short axis labels: `R$1.2K`, `−$300`. */
private fun compactAmountFormatter(
    currency: CurrencyCode,
    locale: Locale
): CartesianValueFormatter {
    val format = compactAmountFormat(currency, locale)
    return CartesianValueFormatter { _, value -> format(value) }
}

/** The budgets of the month added up, as on the Budgets screen. */
@Composable
internal fun BudgetsCard(summary: BudgetSummary) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val over = summary.remaining.amount.signum() < 0
    DashboardCard(title = R.string.feature_dashboard_ui_budgets_title) {
        FlowRow(
            itemVerticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
        ) {
            MoneyText(summary.totalSpent, style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(
                    R.string.feature_dashboard_ui_budgets_of,
                    maskedAmount(summary.totalBudget)
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = dims.spacing.xxs),
            )
        }
        LimitProgressBar(
            fraction = (summary.usedFraction ?: 0.0).toFloat(),
            projectedFraction = summary.projectedFraction?.toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .height(dims.bar.thick),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (over) {
                    stringResource(
                        R.string.feature_dashboard_ui_budgets_over,
                        maskedAmount(summary.remaining.copy(amount = summary.remaining.amount.abs()))
                    )
                } else {
                    stringResource(
                        R.string.feature_dashboard_ui_budgets_left,
                        maskedAmount(summary.remaining)
                    )
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (over) SecuroTheme.extendedColors.expense else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            val used = summary.usedFraction
            if (used != null) {
                Text(
                    stringResource(
                        R.string.feature_dashboard_ui_budgets_used,
                        formatPercent(used, locale)
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (summary.totalProjected.amount > summary.totalSpent.amount) {
            Text(
                stringResource(
                    R.string.feature_dashboard_ui_budgets_expected,
                    maskedAmount(summary.totalProjected)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (summary.overCount > 0 || summary.warningCount > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                if (summary.overCount > 0) {
                    StatusBadge(
                        pluralStringResource(
                            R.plurals.feature_dashboard_ui_budgets_over_count,
                            summary.overCount,
                            summary.overCount
                        ),
                        SecuroTheme.extendedColors.expense,
                        size = BadgeSize.Large,
                    )
                }
                if (summary.warningCount > 0) {
                    StatusBadge(
                        pluralStringResource(
                            R.plurals.feature_dashboard_ui_budgets_warning_count,
                            summary.warningCount,
                            summary.warningCount
                        ),
                        SecuroTheme.extendedColors.warning,
                        size = BadgeSize.Large,
                    )
                }
            }
        }
    }
}

/** An amount inside a sentence, masked in privacy mode like [MoneyText]. */
@Composable
@ReadOnlyComposable
private fun maskedAmount(money: Money): String {
    val locale = LocalLocale.current.platformLocale
    return if (LocalHideAmounts.current) MASKED_AMOUNT else money.format(locale)
}

/** The donut's hole, as a fraction of its size. */
private const val DONUT_HOLE = 0.68f
private const val VALUE_AXIS_TICKS = 4

/** No slice picked: the donut's middle shows the total. */
internal const val NO_SLICE = -1
