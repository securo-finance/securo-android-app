package com.usesecuro.feature.assets.ui.performance

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.assets.repositoryapi.PerformancePoint
import com.usesecuro.feature.assets.repositoryapi.PortfolioPerformance
import com.usesecuro.feature.assets.ui.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

/**
 * The portfolio's return over the period (its own color first), and each benchmark's in theirs from
 * its start (a gap before it). Percentages from 0 at the start, as Securo rebases them.
 */
@Composable
internal fun PerformanceChart(result: PortfolioPerformance, keys: List<String>, colors: List<Color>, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val chart = rememberCartesianChart(
        rememberLineCartesianLayer(
            remember(colors, dims) {
                LineCartesianLayer.LineProvider.series(
                    colors.map { color ->
                        LineCartesianLayer.Line(
                            fill = LineCartesianLayer.LineFill.single(Fill(color)),
                            stroke = LineCartesianLayer.LineStroke.Continuous(dims.chart.lineThick),
                        )
                    },
                )
            },
            CartesianLayerRangeProvider.fitted(),
        ),
        startAxis = VerticalAxis.rememberStart(
            valueFormatter = remember(locale) { CartesianValueFormatter { _, value -> percent(value, locale) } },
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            valueFormatter = remember { CartesianValueFormatter { context, value -> context.extraStore[LabelsKey].getOrElse(value.toInt()) { "" } } },
        ),
    )
    val model = remember(result, keys, locale) {
        val labels = DateTimeFormatter.ofPattern("d MMM yy", locale)
        val weeks = weekly(result.points)
        CartesianChartModel(
            listOf(
                LineCartesianLayerModel.build {
                    series(weeks.map { it.portfolio })
                    keys.forEach { key -> series(weeks.map { it.benchmarks[key] }) }
                },
            ),
            MutableExtraStore().apply { this[LabelsKey] = weeks.map { it.date.toJavaLocalDate().format(labels) } },
        )
    }
    val description = stringResource(R.string.feature_assets_ui_performance_chart)
    CartesianChartHost(
        chart = chart,
        model = model,
        modifier = modifier.fillMaxWidth().height(dims.chart.heightMedium).semantics { contentDescription = description },
    )
}

private val LabelsKey = ExtraStore.Key<List<String>>()

/**
 * One point a week from the first to the last, each the latest known by then (a benchmark only
 * once it has started): the chart's x positions are evenly spaced, so time must be too. Securo's
 * points are denser where the portfolio changed.
 */
internal fun weekly(points: List<PerformancePoint>): List<PerformancePoint> {
    val sorted = points.sortedBy { it.date }
    val first = sorted.firstOrNull()?.date ?: return emptyList()
    val last = sorted.last().date
    val dates = generateSequence(first) { LocalDate.fromEpochDays(it.toEpochDays() + DAYS_PER_WEEK) }
        .takeWhile { it < last }.toList() + last
    var index = 0
    var latest = sorted.first()
    // Each benchmark's latest value, once it has one.
    val benchmarks = mutableMapOf<String, Double>()
    return dates.map { date ->
        while (index < sorted.size && sorted[index].date <= date) {
            latest = sorted[index]
            benchmarks.putAll(latest.benchmarks)
            index++
        }
        PerformancePoint(date, latest.portfolio, benchmarks.toMap())
    }
}

private const val DAYS_PER_WEEK = 7
