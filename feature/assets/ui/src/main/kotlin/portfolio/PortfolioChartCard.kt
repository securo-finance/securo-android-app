package com.usesecuro.feature.assets.ui.portfolio

import kotlinx.datetime.daysUntil
import androidx.compose.material3.FilterChip
import com.usesecuro.feature.assets.repositoryapi.InvestedPoint
import kotlinx.datetime.toKotlinLocalDate
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.checklessSegmentColors
import com.usesecuro.core.ui.layout.BalancedRow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.marker.DefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.marker.rememberDefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.rememberAxisLabelComponent
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.PortfolioTrend
import com.usesecuro.feature.assets.ui.R
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import kotlinx.datetime.toJavaLocalDate

private val DatesKey = ExtraStore.Key<List<String>>()
private val TotalsKey = ExtraStore.Key<FloatArray>()

private enum class PortfolioStyle { STACKED, LINES }

/** The web's "Portfolio value": by wallet or by asset, stacked or as lines, with the total. */
@Composable
internal fun PortfolioChartCard(
    trend: PortfolioTrend,
    groups: List<AssetGroup>,
    modifier: Modifier = Modifier,
    // The holdings' current total: the trend's own total can lag behind a price just refreshed,
    // which showed two different totals on the same screen.
    total: Money = trend.total,
    /** Net money put in over time (Securo 0.24), drawn as a dashed line; `null` from an older server. */
    invested: List<InvestedPoint>? = null,
    /** The width it's given, with no cap or margins of its own (the wide grid, which spaces it). */
    fillWidth: Boolean = false,
) {
    val dims = MaterialTheme.dims
    var grouping by rememberSaveable { mutableStateOf(PortfolioGrouping.WALLET) }
    var style by rememberSaveable { mutableStateOf(PortfolioStyle.STACKED) }
    var range by rememberSaveable { mutableStateOf(PortfolioRange.ALL) }
    // No history to chart at all: no card.
    if (trend.points.size < 2) return
    val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
    val shown = remember(trend, range, today) { trend.window(range.from(today), today) }
    val data = remember(shown, groups, grouping) { buildPortfolioChart(shown, groups, grouping) }
    val investedLine = remember(data, invested) { invested?.takeIf { it.isNotEmpty() }?.let { investedOn(data.dates, it) } }
    val ungroupedName = stringResource(R.string.feature_assets_ui_ungrouped)
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current
    val surface = MaterialTheme.colorScheme.surface
    val fallback = MaterialTheme.colorScheme.primary
    val colors =
        remember(data, fallback) { data.series.map { parseCategoryColor(it.color) ?: fallback } }

    // Filled, like every chart and summary card.
    SecuroCard(
        // The wide grid spaces it: the width it's given, with no margins of its own.
        if (fillWidth) {
            modifier.fillMaxWidth()
        } else {
            modifier.widthIn(max = dims.layout.contentMaxWidth).fillMaxWidth().padding(horizontal = dims.spacing.l)
        },
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            // Just the title: "Total value" right above the card already shows the total.
            Text(
                stringResource(R.string.feature_assets_ui_portfolio_value),
                style = MaterialTheme.typography.titleMedium,
            )
            // Securo 0.24's chart period; short labels side by side.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                PortfolioRange.entries.forEach { option ->
                    FilterChip(
                        selected = range == option,
                        onClick = { range = option },
                        label = { Text(stringResource(option.labelRes)) },
                    )
                }
            }
            if (data.dates.size < 2 || data.series.isEmpty()) {
                Text(
                    stringResource(R.string.feature_assets_ui_performance_no_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            // Side by side when both fit, else one under the other (large text, narrow phones).
            BalancedRow(
                horizontalSpacing = dims.spacing.s,
                verticalSpacing = dims.spacing.s,
                modifier = Modifier.fillMaxWidth()
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PortfolioGrouping.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = grouping == option,
                            onClick = { grouping = option },
                            shape = SegmentedButtonDefaults.itemShape(
                                index,
                                PortfolioGrouping.entries.size
                            ),
                            // No check mark, so the labels get the room; muted unselected labels keep a second cue.
                            colors = checklessSegmentColors(),
                            icon = {},
                        ) {
                            SegmentedLabel(stringResource(if (option == PortfolioGrouping.WALLET) R.string.feature_assets_ui_by_wallet else R.string.feature_assets_ui_by_asset))
                        }
                    }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PortfolioStyle.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = style == option,
                            onClick = { style = option },
                            shape = SegmentedButtonDefaults.itemShape(
                                index,
                                PortfolioStyle.entries.size
                            ),
                            // No check mark, so the labels get the room; muted unselected labels keep a second cue.
                            colors = checklessSegmentColors(),
                            icon = {},
                        ) {
                            SegmentedLabel(stringResource(if (option == PortfolioStyle.STACKED) R.string.feature_assets_ui_stacked else R.string.feature_assets_ui_lines))
                        }
                    }
                }
            }
            val stacked = style == PortfolioStyle.STACKED
            // Stacked: the running sums, drawn top band first so each lower band covers the one above's area.
            val drawOrder = remember(data, stacked) {
                if (stacked) data.series.indices.reversed()
                    .toList() else data.series.indices.toList()
            }
            val investedColor = MaterialTheme.colorScheme.onSurface
            val lines = remember(colors, stacked, surface, drawOrder, investedLine, investedColor) {
                LineCartesianLayer.LineProvider.series(
                    drawOrder.map { index ->
                        val color = colors[index]
                        LineCartesianLayer.Line(
                            fill = LineCartesianLayer.LineFill.single(Fill(color)),
                            stroke = LineCartesianLayer.LineStroke.Continuous(if (stacked) dims.chart.lineThin else dims.chart.line),
                            areaFill = if (stacked) LineCartesianLayer.AreaFill.single(
                                Fill(
                                    color.copy(
                                        alpha = 0.35f
                                    ).compositeOver(surface)
                                )
                            ) else null,
                            interpolator = LineCartesianLayer.Interpolator.cubic(),
                        )
                    } + listOfNotNull(
                        // Net invested on top, dashed and never stacked, as on the web.
                        investedLine?.let {
                            LineCartesianLayer.Line(
                                fill = LineCartesianLayer.LineFill.single(Fill(investedColor)),
                                stroke = LineCartesianLayer.LineStroke.Dashed(dims.chart.line),
                                interpolator = LineCartesianLayer.Interpolator.cubic(),
                            )
                        },
                    ),
                )
            }
            val axisLabel = rememberAxisLabelComponent()
            val chart = rememberCartesianChart(
                rememberLineCartesianLayer(lines),
                startAxis = VerticalAxis.rememberStart(
                    label = axisLabel.takeUnless { hideAmounts },
                    valueFormatter = remember(trend.total.currency, locale) {
                        val format = compactAmountFormat(trend.total.currency, locale)
                        CartesianValueFormatter { _, value -> format(value) }
                    },
                    itemPlacer = remember { VerticalAxis.ItemPlacer.count(VALUE_AXIS_TICKS) },
                    labelAlignment = VerticalAxis.LabelAlignment.Start,
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = remember {
                        CartesianValueFormatter { context, value ->
                            context.extraStore[DatesKey].getOrElse(
                                value.toInt()
                            ) { "" }
                        }
                    },
                ),
                marker = rememberDefaultCartesianMarker(
                    valueFormatter = remember(hideAmounts, locale, trend.total.currency) {
                        DefaultCartesianMarker.ValueFormatter { context, target ->
                            val total = context.extraStore[TotalsKey].getOrNull(target.index)
                            val amount = if (hideAmounts || total == null) MASKED_AMOUNT else Money(
                                BigDecimal(total.toDouble()).setScale(
                                    2,
                                    java.math.RoundingMode.HALF_EVEN
                                ),
                                trend.total.currency
                            ).format(locale)
                            context.extraStore[DatesKey].getOrElse(target.index) { "" } + "  " + amount
                        }
                    },
                ),
            )
            // Within about six months, month labels alone repeat: the day shows too, as on the web.
            val shortSpan = data.dates.first().daysUntil(data.dates.last()) <= SHORT_SPAN_DAYS
            val formatter = remember(locale, shortSpan) { DateTimeFormatter.ofPattern(if (shortSpan) "d MMM" else "MMM yy", locale) }
            val model = remember(data, stacked, drawOrder, formatter, investedLine) {
                val values = if (stacked) stack(data.series) else data.series.map { it.values }
                CartesianChartModel(
                    listOf(
                        LineCartesianLayerModel.build {
                            drawOrder.forEach { series(values[it]) }
                            investedLine?.let { series(it) }
                        },
                    ),
                    MutableExtraStore().apply {
                        this[DatesKey] = data.dates.map { it.toJavaLocalDate().format(formatter) }
                        this[TotalsKey] = data.totals
                    },
                )
            }
            val description = stringResource(
                R.string.feature_assets_ui_portfolio_description,
                if (hideAmounts) MASKED_AMOUNT else total.format(locale)
            )
            CartesianChartHost(
                chart = chart,
                model = model,
                modifier = Modifier.fillMaxWidth().height(dims.chart.heightLarge)
                    .semantics { contentDescription = description })
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
            ) {
                if (investedLine != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus),
                    ) {
                        Spacer(Modifier.size(dims.chart.legendDot).background(investedColor, CircleShape))
                        Text(
                            stringResource(R.string.feature_assets_ui_chart_invested),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                data.series.forEachIndexed { index, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
                    ) {
                        Spacer(
                            Modifier.size(dims.chart.legendDot)
                                .background(colors[index], CircleShape)
                        )
                        Text(
                            item.name ?: ungroupedName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (investedLine != null) {
                Text(
                    stringResource(R.string.feature_assets_ui_chart_invested_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val VALUE_AXIS_TICKS = 5

/** Up to this span, month labels alone repeat (the web's `SHORT_SPAN_DAYS`). */
private const val SHORT_SPAN_DAYS = 186

/**
 * Where the portfolio chart will be, while its first download is on its way: about its height, so
 * the holdings below don't jump down when it arrives. [fillWidth] as on [PortfolioChartCard].
 */
@Composable
internal fun PortfolioChartPlaceholder(modifier: Modifier = Modifier, fillWidth: Boolean = false) {
    val dims = MaterialTheme.dims
    ShimmerCards(
        if (fillWidth) {
            modifier.fillMaxWidth()
        } else {
            modifier.widthIn(max = dims.layout.contentMaxWidth).fillMaxWidth().padding(horizontal = dims.spacing.l)
        },
        heights = listOf(dims.skeleton.chartCard),
    )
}
