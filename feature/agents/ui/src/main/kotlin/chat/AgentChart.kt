package com.usesecuro.feature.agents.ui.chat

import android.icu.text.CompactDecimalFormat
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.ColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.marker.DefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.marker.rememberDefaultCartesianMarker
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
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.agents.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * A `securo-chart` block of an answer, drawn with the app's own charts. The JSON is read off the
 * main thread; until then (one frame) a placeholder of the chart's size keeps the answer from
 * jumping. A block the chat can't draw shows as code, so the person still sees what came.
 */
@Composable
internal fun AgentChartBlock(json: String, code: @Composable (String) -> Unit) {
    val state by produceState<ChartState>(ChartState.Reading, json) {
        value = withContext(Dispatchers.Default) { decodeAgentChart(json) }?.let(ChartState::Ready) ?: ChartState.Invalid
    }
    when (val current = state) {
        ChartState.Reading -> ChartPlaceholder()
        ChartState.Invalid -> code(json)
        is ChartState.Ready -> AgentChartCard(current.spec)
    }
}

private sealed interface ChartState {
    data object Reading : ChartState

    data object Invalid : ChartState

    data class Ready(val spec: AgentChartSpec) : ChartState
}

/** Where a chart will be: while the agent is still writing it, and for the frame it takes to read. */
@Composable
internal fun ChartPlaceholder() {
    val dims = MaterialTheme.dims
    ShimmerBlock(
        Modifier.fillMaxWidth().height(dims.chart.heightLarge),
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
internal fun AgentChartCard(spec: AgentChartSpec) {
    val dims = MaterialTheme.dims
    val palette = SecuroTheme.extendedColors.chartSeries
    val colors = remember(spec, palette) {
        val count = if (spec.kind == AgentChartSpec.Kind.PIE) spec.labels.size else spec.series.size
        List(count) { i -> spec.series.getOrNull(i)?.color.takeIf { spec.kind != AgentChartSpec.Kind.PIE }?.let(::parseCategoryColor) ?: palette[i % palette.size] }
    }
    val description = spec.title ?: stringResource(R.string.feature_agents_ui_chart)
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
        Column(
            Modifier.fillMaxWidth().padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
        ) {
            spec.title?.let { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
            spec.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            when {
                spec.isEmpty -> Text(
                    stringResource(R.string.feature_agents_ui_chart_no_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                spec.kind == AgentChartSpec.Kind.PIE -> PieBody(spec, colors, description)
                else -> CartesianBody(spec, colors, description)
            }
        }
    }
}

@Composable
private fun CartesianBody(spec: AgentChartSpec, colors: List<Color>, description: String) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current && spec.currency != null
    val layer = when (spec.kind) {
        AgentChartSpec.Kind.BAR -> rememberColumnCartesianLayer(
            columnProvider = remember(colors) {
                val shape = RoundedCornerShape(topStart = dims.corner.extraSmall, topEnd = dims.corner.extraSmall)
                ColumnCartesianLayer.ColumnProvider.series(colors.map { LineComponent(Fill(it), dims.chart.column, shape) })
            },
            columnCollectionSpacing = dims.chart.groupGap,
            mergeMode = remember { ColumnCartesianLayer.MergeMode.Grouped(columnSpacing = dims.chart.columnGap) },
        )
        else -> rememberLineCartesianLayer(
            remember(colors, spec.kind) {
                LineCartesianLayer.LineProvider.series(colors.map { line(it, dims.chart.lineThick, area = spec.kind == AgentChartSpec.Kind.AREA) })
            },
            CartesianLayerRangeProvider.fitted(),
        )
    }
    val valueFormat = remember(spec.currency, locale) { valueFormat(spec.currency, locale) }
    val chart = rememberCartesianChart(
        layer,
        startAxis = VerticalAxis.rememberStart(
            label = rememberAxisLabelComponent().takeUnless { hideAmounts },
            valueFormatter = remember(valueFormat) { CartesianValueFormatter { _, value -> valueFormat.compact(value) } },
            itemPlacer = remember { VerticalAxis.ItemPlacer.count(AXIS_STEPS) },
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            valueFormatter = remember { CartesianValueFormatter { context, value -> context.extraStore[LabelsKey].getOrElse(value.toInt()) { "" } } },
        ),
        marker = rememberDefaultCartesianMarker(valueFormatter = remember(spec, colors, valueFormat, hideAmounts) { marker(spec, colors, valueFormat, hideAmounts) }),
    )
    val model = remember(spec) {
        val extras = MutableExtraStore().apply { this[LabelsKey] = spec.labels }
        val layerModel = if (spec.kind == AgentChartSpec.Kind.BAR) {
            ColumnCartesianLayerModel.build { spec.series.forEach { series(it.values.map { v -> v ?: 0.0 }) } }
        } else {
            LineCartesianLayerModel.build { spec.series.forEach { series(it.values) } }
        }
        CartesianChartModel(listOf(layerModel), extras)
    }
    CartesianChartHost(
        chart = chart,
        model = model,
        modifier = Modifier.fillMaxWidth().height(dims.chart.heightLarge).semantics { contentDescription = description },
    )
    if (spec.series.size > 1) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
            spec.series.forEachIndexed { i, series -> Legend(colors[i], series.name.orEmpty()) }
        }
    }
}

@Composable
private fun PieBody(spec: AgentChartSpec, colors: List<Color>, description: String) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current && spec.currency != null
    val values = spec.series.first().values.map { (it ?: 0.0).coerceAtLeast(0.0) }
    val total = values.sum()
    val pie = rememberPieChart(
        sliceProvider = remember(colors) { PieChart.SliceProvider.series(colors.map { PieChart.Slice(Fill(it)) }) },
        spacing = dims.chart.sliceGapThin,
        innerSize = remember { PieSize.Inner.fraction(PIE_HOLE) },
    )
    val model = remember(spec) { PieChartModel(FloatArray(values.size) { values[it].toFloat() }) }
    val valueFormat = remember(spec.currency, locale) { valueFormat(spec.currency, locale) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        PieChartHost(chart = pie, model = model, modifier = Modifier.size(dims.chart.donutSmall).semantics { contentDescription = description })
    }
    spec.labels.forEachIndexed { i, label ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            Dot(colors[i])
            Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(if (hideAmounts) MASKED_AMOUNT else valueFormat.full(values[i]), style = MaterialTheme.typography.bodyMedium)
            if (total > 0) {
                Text(
                    formatPercent(values[i] / total, locale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    val dims = MaterialTheme.dims
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Dot(color)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Dot(color: Color) {
    Spacer(Modifier.size(MaterialTheme.dims.chart.legendDot).background(color, CircleShape))
}

/** A smooth line, with a fading area under it for an area chart. */
private fun line(color: Color, thickness: androidx.compose.ui.unit.Dp, area: Boolean) = LineCartesianLayer.Line(
    fill = LineCartesianLayer.LineFill.single(Fill(color)),
    stroke = LineCartesianLayer.LineStroke.Continuous(thickness),
    areaFill = if (area) LineCartesianLayer.AreaFill.single(Fill.verticalGradient(color.copy(alpha = AREA_ALPHA), color.copy(alpha = 0f))) else null,
    interpolator = LineCartesianLayer.Interpolator.cubic(),
)

/** The point's label, then each series' value in its color. */
private fun marker(spec: AgentChartSpec, colors: List<Color>, format: ValueFormat, hidden: Boolean) =
    DefaultCartesianMarker.ValueFormatter { _, target ->
        buildAnnotatedString {
            append(spec.labels.getOrElse(target.index) { "" })
            spec.series.forEachIndexed { i, series ->
                val value = series.values.getOrNull(target.index) ?: return@forEachIndexed
                append("  ")
                withStyle(SpanStyle(color = colors[i], fontWeight = FontWeight.SemiBold)) {
                    append(if (hidden) MASKED_AMOUNT else format.full(value))
                }
            }
        }
    }

/** Amounts in the chart's currency, or plain numbers when it has none. */
private class ValueFormat(val compact: (Double) -> String, val full: (Double) -> String)

private fun valueFormat(currency: String?, locale: Locale): ValueFormat {
    val code = currency?.let { runCatching { CurrencyCode(it) }.getOrNull() }
    if (code != null) {
        return ValueFormat(
            compact = compactAmountFormat(code, locale),
            full = { Money(BigDecimal.valueOf(it).setScale(Money.SCALE, RoundingMode.HALF_EVEN), code).format(locale) },
        )
    }
    val compact = CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).apply { maximumFractionDigits = 1 }
    val full = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }
    return ValueFormat(compact = { compact.format(it) }, full = { full.format(it) })
}

/** One label per point, for the bottom axis. */
private val LabelsKey = ExtraStore.Key<List<String>>()

private const val AXIS_STEPS = 4
private const val PIE_HOLE = 0.6f
private const val AREA_ALPHA = 0.25f
