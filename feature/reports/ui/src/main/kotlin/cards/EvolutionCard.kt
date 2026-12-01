package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.ColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.marker.rememberDefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.LineComponent
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.parseCategoryColor
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Net worth evolution, like the web: accounts, assets and liabilities stacked per period (liabilities
 * below zero), with net worth as a dashed line over them.
 */
@Composable
internal fun EvolutionCard(p: ReportPresentation) {
    val dims = MaterialTheme.dims
    val primary = MaterialTheme.colorScheme.primary
    // The server's breakdown colors, so the chart matches the summary above.
    val seriesColors = remember(p) {
        val server = p.report.breakdowns.associate { it.key to parseCategoryColor(it.color) }
        EvolutionKeys.map { key -> server[key] ?: EvolutionFallbackColors.getValue(key) }
    }
    ReportCard(stringResource(R.string.feature_reports_ui_evolution)) {
        val chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                columnProvider = remember(seriesColors) {
                    ColumnCartesianLayer.ColumnProvider.series(seriesColors.map {
                        LineComponent(
                            Fill(
                                it
                            ), dims.chart.columnWide
                        )
                    })
                },
                columnCollectionSpacing = dims.chart.groupGap,
                mergeMode = remember { ColumnCartesianLayer.MergeMode.Stacked },
            ),
            rememberLineCartesianLayer(remember(primary) {
                LineCartesianLayer.LineProvider.series(
                    smoothLine(primary, dims.chart.line, dashed = true)
                )
            }),
            startAxis = rememberAmountAxis(
                p.report.currency,
                labelAlignment = VerticalAxis.LabelAlignment.Start
            ),
            bottomAxis = rememberPeriodAxis(),
            marker = rememberDefaultCartesianMarker(
                valueFormatter = rememberMarkerFormatter(remember(primary, seriesColors) {
                    listOf(
                        primary
                    ) + seriesColors
                }),
            ),
        )
        val model = remember(p) { evolutionModel(p) }
        val description = stringResource(
            R.string.feature_reports_ui_evolution_description,
            hiddenOr(p.primaryValue)
        )
        CartesianChartHost(
            chart = chart,
            model = model,
            modifier = Modifier
                .fillMaxWidth()
                .height(dims.chart.heightLarge)
                .semantics { contentDescription = description },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            LegendItem(primary, R.string.feature_reports_ui_net_worth)
            LegendItem(seriesColors[0], R.string.feature_reports_ui_accounts)
            LegendItem(seriesColors[1], R.string.feature_reports_ui_assets)
            LegendItem(seriesColors[2], R.string.feature_reports_ui_liabilities)
        }
    }
}

/** The web's colors, for when the server sends none. */
private val EvolutionFallbackColors = mapOf(
    "accounts" to Color(0xFF6366F1),
    "assets" to Color(0xFFF59E0B),
    "liabilities" to Color(0xFFF43F5E),
)

/** Stacked columns plus the net worth line; the marker shows net worth, then each breakdown. */
private fun evolutionModel(p: ReportPresentation): CartesianChartModel {
    val points = p.report.points
    fun money(value: BigDecimal) =
        Money(value.setScale(Money.SCALE, RoundingMode.HALF_EVEN), p.report.currency)

    val extras = MutableExtraStore().apply {
        this[LabelsKey] = p.labels
        this[AmountsKey] = listOf(points.map { money(it.value) }) + EvolutionKeys.map { key ->
            points.map { point -> point.breakdowns[key]?.let { money(if (key == LIABILITIES_KEY) it.abs() else it) } }
        }
    }
    return CartesianChartModel(
        listOf(
            ColumnCartesianLayerModel.build { p.evolution.forEach { series(it) } },
            LineCartesianLayerModel.build { series(p.values) },
        ),
        extras,
    )
}
