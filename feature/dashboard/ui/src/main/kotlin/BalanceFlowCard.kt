package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.RangeCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberRangeAreaCartesianLayer
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.cartesian.marker.DefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.marker.rememberDefaultCartesianMarker
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.rememberAxisLabelComponent
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.designsystem.theme.CHART_BAND_ALPHA
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.core.ui.month.formatMonthYear
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.util.Locale

/*
 * "Balance evolution", as on the web dashboard: the month's change since it opened (income color,
 * with a fading area), the median of past months (muted) and their middle 50% (a muted band), or
 * a single past month drawn dashed. A press shows each day's figures in the marker; the sentence
 * under the chart speaks of the last day with a balance.
 */

private val BalanceFlowAmountsKey = ExtraStore.Key<BalanceFlowSeries>()

/** Exact amounts for the marker, per day (index 0 is day 1). */
private data class BalanceFlowSeries(
    val current: List<Money?>,
    val reference: List<Money?>,
    val lower: List<Money?>,
    val upper: List<Money?>,
)

@Composable
internal fun BalanceFlowCard(flow: BalanceFlow) {
    val dims = MaterialTheme.dims
    DashboardCard(title = R.string.feature_dashboard_ui_balance_flow) {
        PeriodChangeRow(flow.periodChange)
        BalanceFlowChart(
            flow,
            Modifier
                .fillMaxWidth()
                .height(dims.chart.heightMedium),
        )
        BalanceFlowLegend(flow)
        flow.footer?.let { footer ->
            Text(
                buildAnnotatedString {
                    append(footerSentence(footer, flow.comparisonMonth))
                    if (footer.direction != BalanceFlowFooter.Direction.EQUAL) {
                        append(' ')
                        withStyle(SpanStyle(color = changeColor(footer.direction == BalanceFlowFooter.Direction.ABOVE))) {
                            append(if (footer.direction == BalanceFlowFooter.Direction.ABOVE) ARROW_UP else ARROW_DOWN)
                        }
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Period change" and the change so far, green up and red down like the web. */
@Composable
private fun PeriodChangeRow(change: Money) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.feature_dashboard_ui_balance_flow_period_change),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        val sign = change.amount.signum()
        Text(
            signedAmount(
                Money(change.amount.abs(), change.currency),
                when (sign) {
                    1 -> AmountSign.IN
                    -1 -> AmountSign.OUT
                    else -> AmountSign.NONE
                },
            ),
            style = MaterialTheme.typography.titleMedium,
            color = if (sign == 0) MaterialTheme.colorScheme.onSurfaceVariant else changeColor(sign > 0),
        )
    }
}

@Composable
@ReadOnlyComposable
private fun changeColor(up: Boolean): Color =
    if (up) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense

/** The sentence under the chart, with amounts masked in privacy mode. */
@Composable
@ReadOnlyComposable
private fun footerSentence(footer: BalanceFlowFooter, comparisonMonth: LocalDate?): String {
    val reference = hiddenOr(footer.reference)
    val delta = hiddenOr(footer.delta)
    if (comparisonMonth == null) {
        return when (footer.direction) {
            BalanceFlowFooter.Direction.ABOVE ->
                stringResource(R.string.feature_dashboard_ui_balance_flow_vs_median_above, footer.day, delta, reference)
            BalanceFlowFooter.Direction.BELOW ->
                stringResource(R.string.feature_dashboard_ui_balance_flow_vs_median_below, footer.day, delta, reference)
            BalanceFlowFooter.Direction.EQUAL ->
                stringResource(R.string.feature_dashboard_ui_balance_flow_vs_median_equal, footer.day, reference)
        }
    }
    val month = formatMonthYear(comparisonMonth, LocalLocale.current.platformLocale)
    return when (footer.direction) {
        BalanceFlowFooter.Direction.ABOVE ->
            stringResource(R.string.feature_dashboard_ui_balance_flow_vs_month_above, footer.day, delta, month, reference)
        BalanceFlowFooter.Direction.BELOW ->
            stringResource(R.string.feature_dashboard_ui_balance_flow_vs_month_below, footer.day, delta, month, reference)
        BalanceFlowFooter.Direction.EQUAL ->
            stringResource(R.string.feature_dashboard_ui_balance_flow_vs_month_equal, footer.day, month, reference)
    }
}

@Composable
private fun BalanceFlowChart(flow: BalanceFlow, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current
    val currentColor = SecuroTheme.extendedColors.income
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val single = flow.comparisonMonth != null
    // One curve for the lines and the band, so the band's edges follow the median's shape.
    val interpolator = remember { LineCartesianLayer.Interpolator.cubic() }
    val lines = remember(currentColor, mutedColor, single, interpolator, dims.chart.line) {
        LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.Line(
                fill = LineCartesianLayer.LineFill.single(Fill(currentColor)),
                stroke = LineCartesianLayer.LineStroke.Continuous(dims.chart.line),
                areaFill = LineCartesianLayer.AreaFill.single(
                    Fill.verticalGradient(currentColor.copy(alpha = CURRENT_AREA_ALPHA), currentColor.copy(alpha = 0f)),
                ),
                interpolator = interpolator,
            ),
            LineCartesianLayer.Line(
                fill = LineCartesianLayer.LineFill.single(Fill(mutedColor)),
                stroke = if (single) {
                    LineCartesianLayer.LineStroke.Dashed(dims.chart.line)
                } else {
                    LineCartesianLayer.LineStroke.Continuous(dims.chart.line)
                },
                interpolator = interpolator,
            ),
        )
    }
    val bandFill = remember(mutedColor) { Fill(mutedColor.copy(alpha = CHART_BAND_ALPHA)) }
    val axisLabel = rememberAxisLabelComponent()
    val currency = flow.periodChange.currency
    val chart = rememberCartesianChart(
        rememberRangeAreaCartesianLayer(bandFill, interpolator),
        rememberLineCartesianLayer(lines),
        startAxis = VerticalAxis.rememberStart(
            label = axisLabel.takeUnless { hideAmounts },
            valueFormatter = remember(currency, locale) { compactAmountFormatter(currency, locale) },
            itemPlacer = remember { VerticalAxis.ItemPlacer.count(VALUE_AXIS_TICKS) },
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            // Day numbers: x is the day's index.
            valueFormatter = remember { CartesianValueFormatter { _, value -> (value.toInt() + 1).toString() } },
        ),
        marker = rememberDefaultCartesianMarker(valueFormatter = rememberBalanceFlowMarker(currentColor, mutedColor)),
    )
    val model = remember(flow) { balanceFlowModel(flow) }
    val description = chartDescription(flow)
    CartesianChartHost(
        chart = chart,
        model = model,
        modifier = modifier.semantics { contentDescription = description },
    )
}

private fun balanceFlowModel(flow: BalanceFlow): CartesianChartModel {
    fun List<Money?>.values(): List<BigDecimal?> = map { it?.amount }
    return CartesianChartModel(
        listOf(
            RangeCartesianLayerModel.build { band(flow.lowerQuartile.values(), flow.upperQuartile.values()) },
            LineCartesianLayerModel.build {
                series(flow.current.values())
                series(flow.reference.values())
            },
        ),
        MutableExtraStore().apply {
            this[BalanceFlowAmountsKey] = BalanceFlowSeries(flow.current, flow.reference, flow.lowerQuartile, flow.upperQuartile)
        },
    )
}

/** "Day 12  +$340  $210  $80 – $390": the day, then each figure in its series' color. */
@Composable
private fun rememberBalanceFlowMarker(currentColor: Color, mutedColor: Color): DefaultCartesianMarker.ValueFormatter {
    val hideAmounts = LocalHideAmounts.current
    val locale = LocalLocale.current.platformLocale
    val dayPattern = stringResource(R.string.feature_dashboard_ui_balance_flow_day)
    return remember(currentColor, mutedColor, hideAmounts, locale, dayPattern) {
        DefaultCartesianMarker.ValueFormatter { context, target ->
            val series = context.extraStore[BalanceFlowAmountsKey]
            fun Money.shown() = if (hideAmounts) MASKED_AMOUNT else format(locale)
            buildAnnotatedString {
                append(String.format(locale, dayPattern, target.index + 1))
                val bold = FontWeight.SemiBold
                series.current.getOrNull(target.index)?.let {
                    append("  ")
                    withStyle(SpanStyle(color = currentColor, fontWeight = bold)) { append(it.shown()) }
                }
                series.reference.getOrNull(target.index)?.let {
                    append("  ")
                    withStyle(SpanStyle(color = mutedColor, fontWeight = bold)) { append(it.shown()) }
                }
                val lower = series.lower.getOrNull(target.index)
                val upper = series.upper.getOrNull(target.index)
                if (lower != null && upper != null) {
                    append("  ")
                    withStyle(SpanStyle(color = mutedColor)) { append("${lower.shown()} – ${upper.shown()}") }
                }
            }
        }
    }
}

/** The legend: this month, then the median (or the month compared with), then the band if any. */
@Composable
private fun BalanceFlowLegend(flow: BalanceFlow) {
    val dims = MaterialTheme.dims
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val locale = LocalLocale.current.platformLocale
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        LegendItem(SecuroTheme.extendedColors.income, R.string.feature_dashboard_ui_balance_flow_current_legend)
        val month = flow.comparisonMonth
        if (month != null) {
            LegendItem(muted, formatMonthYear(month, locale))
        } else if (flow.reference.any { it != null }) {
            LegendItem(muted, R.string.feature_dashboard_ui_balance_flow_median_legend)
        }
        if (flow.hasBand) {
            LegendItem(muted.copy(alpha = CHART_BAND_ALPHA), R.string.feature_dashboard_ui_balance_flow_range_legend)
        }
    }
}

/** What a screen reader says for the chart: the period change and the sentence under it. */
@Composable
@ReadOnlyComposable
private fun chartDescription(flow: BalanceFlow): String {
    val title = stringResource(R.string.feature_dashboard_ui_balance_flow)
    if (LocalHideAmounts.current) return title
    val change = "${stringResource(R.string.feature_dashboard_ui_balance_flow_period_change)}: " +
        hiddenOr(flow.periodChange)
    val footer = flow.footer?.let { footerSentence(it, flow.comparisonMonth) }
    return listOfNotNull(title, change, footer).joinToString(". ")
}

/** Short axis labels: `R$1.2K`, `−$300`. */
private fun compactAmountFormatter(currency: CurrencyCode, locale: Locale): CartesianValueFormatter {
    val format = compactAmountFormat(currency, locale)
    return CartesianValueFormatter { _, value -> format(value) }
}

/** The current line's area, as the web's gradient starts. */
private const val CURRENT_AREA_ALPHA = 0.18f
private const val VALUE_AXIS_TICKS = 4
private const val ARROW_UP = "▲"
private const val ARROW_DOWN = "▼"

@PreviewLightDark
@Composable
private fun BalanceFlowCardPreview() {
    SecuroTheme {
        Surface { BalanceFlowCard(PreviewBalanceFlow) }
    }
}

@PreviewLightDark
@Composable
private fun BalanceFlowCardSingleMonthPreview() {
    SecuroTheme {
        Surface {
            BalanceFlowCard(
                PreviewBalanceFlow.copy(
                    lowerQuartile = emptyList(),
                    upperQuartile = emptyList(),
                    comparisonMonth = LocalDate(2026, 8, 1),
                ),
            )
        }
    }
}
