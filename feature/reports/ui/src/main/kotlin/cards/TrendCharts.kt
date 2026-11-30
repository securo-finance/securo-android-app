package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.CartesianLayer
import com.usesecuro.core.charts.cartesian.layer.ColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.marker.rememberDefaultCartesianMarker
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.LineComponent
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.Money
import com.usesecuro.feature.reports.repositoryapi.ReportType
import java.math.BigDecimal
import java.math.RoundingMode

/** Each report's main chart: the net worth line, income and expense columns, or the cash flow balance. */
@Composable
internal fun TrendCard(p: ReportPresentation, type: ReportType) {
    val dims = MaterialTheme.dims
    val primary = MaterialTheme.colorScheme.primary
    val income = SecuroTheme.extendedColors.income
    val expense = SecuroTheme.extendedColors.expense
    val neutral = MaterialTheme.colorScheme.onSurface

    ReportCard(
        stringResource(
            R.string.feature_reports_ui_over_time,
            stringResource(type.labelRes)
        )
    ) {
        val layers: List<CartesianLayer> = when (type) {
            ReportType.NET_WORTH -> listOf(
                rememberLineCartesianLayer(
                    remember(primary) {
                        LineCartesianLayer.LineProvider.series(
                            smoothLine(
                                primary,
                                dims.chart.lineThick,
                                areaAlpha = 0.3f
                            )
                        )
                    },
                    CartesianLayerRangeProvider.fitted(),
                ),
            )

            ReportType.INCOME_EXPENSES -> listOf(
                rememberColumnCartesianLayer(
                    columnProvider = remember(income, expense) {
                        val shape = RoundedCornerShape(
                            topStart = dims.corner.extraSmall,
                            topEnd = dims.corner.extraSmall
                        )
                        ColumnCartesianLayer.ColumnProvider.series(
                            LineComponent(
                                Fill(income),
                                dims.chart.column,
                                shape
                            ), LineComponent(Fill(expense), dims.chart.column, shape)
                        )
                    },
                    columnCollectionSpacing = dims.chart.groupGap,
                    mergeMode = remember { ColumnCartesianLayer.MergeMode.Grouped(columnSpacing = dims.chart.columnGap) },
                ),
                // Net income as a dashed line over the columns, like the web.
                rememberLineCartesianLayer(remember(neutral) {
                    LineCartesianLayer.LineProvider.series(
                        smoothLine(neutral, dims.chart.lineThin, dashed = true)
                    )
                }),
            )

            ReportType.CASH_FLOW -> listOf(
                rememberLineCartesianLayer(
                    remember(primary) {
                        LineCartesianLayer.LineProvider.series(
                            smoothLine(primary, dims.chart.lineThick, areaAlpha = 0.25f),
                            // The forecast, dashed after today.
                            smoothLine(primary, dims.chart.line, dashed = true),
                        )
                    },
                    CartesianLayerRangeProvider.fitted(),
                ),
            )
        }
        val colors = remember(type, primary, income, expense, neutral) {
            if (type == ReportType.INCOME_EXPENSES) listOf(income, expense, neutral) else listOf(
                primary
            )
        }
        val chart = rememberCartesianChart(
            *layers.toTypedArray(),
            startAxis = rememberAmountAxis(p.report.currency),
            bottomAxis = rememberPeriodAxis(),
            marker = rememberDefaultCartesianMarker(valueFormatter = rememberMarkerFormatter(colors)),
        )
        val model = remember(p) { trendModel(p, type) }
        val description = stringResource(
            R.string.feature_reports_ui_chart_description,
            stringResource(type.labelRes),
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
        when (type) {
            ReportType.INCOME_EXPENSES -> Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                LegendItem(income, R.string.feature_reports_ui_income)
                LegendItem(expense, R.string.feature_reports_ui_expenses)
                LegendItem(neutral, R.string.feature_reports_ui_net)
            }

            ReportType.CASH_FLOW -> Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                LegendItem(primary, R.string.feature_reports_ui_actual)
                LegendItem(primary.copy(alpha = 0.5f), R.string.feature_reports_ui_forecast)
            }

            ReportType.NET_WORTH -> Unit
        }
    }
}

/** Chart data; exact amounts ride along in the extras for the marker. */
private fun trendModel(p: ReportPresentation, type: ReportType): CartesianChartModel {
    val points = p.report.points
    fun money(value: BigDecimal?) =
        value?.let { Money(it.setScale(Money.SCALE, RoundingMode.HALF_EVEN), p.report.currency) }

    val extras = MutableExtraStore().apply { this[LabelsKey] = p.labels }
    val models: List<CartesianLayerModel> = when (type) {
        ReportType.NET_WORTH -> {
            extras[AmountsKey] = listOf(points.map { money(it.value) })
            listOf(LineCartesianLayerModel.build { series(p.values) })
        }

        ReportType.INCOME_EXPENSES -> {
            extras[AmountsKey] = listOf(
                points.map { money(it.breakdowns["income"]?.abs()) },
                points.map { money(it.breakdowns["expenses"]?.abs()) },
                points.map { money(it.value) },
            )
            listOf(
                ColumnCartesianLayerModel.build {
                    series(p.firstSeries)
                    series(p.secondSeries)
                },
                LineCartesianLayerModel.build { series(p.values) },
            )
        }

        ReportType.CASH_FLOW -> {
            extras[AmountsKey] = listOf(points.map { money(it.value) })
            val split = p.forecastIndex
            val actual =
                FloatArray(p.values.size) { if (split !in 0..<it) p.values[it] else Float.NaN }
            // Starts at today so both lines meet.
            val forecast =
                FloatArray(p.values.size) { if (split in 0..it) p.values[it] else Float.NaN }
            listOf(LineCartesianLayerModel.build {
                series(actual)
                series(forecast)
            })
        }
    }
    return CartesianChartModel(models, extras)
}

/** Cash flow: inflow and outflow columns per period. */
@Composable
internal fun FlowsCard(p: ReportPresentation) {
    val dims = MaterialTheme.dims
    val income = SecuroTheme.extendedColors.income
    val expense = SecuroTheme.extendedColors.expense
    ReportCard(stringResource(R.string.feature_reports_ui_inflow_outflow)) {
        val chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                columnProvider = remember(income, expense) {
                    ColumnCartesianLayer.ColumnProvider.series(
                        LineComponent(
                            Fill(income),
                            dims.chart.columnThin
                        ), LineComponent(Fill(expense), dims.chart.columnThin)
                    )
                },
                columnCollectionSpacing = dims.chart.groupGapTight,
                mergeMode = remember { ColumnCartesianLayer.MergeMode.Grouped(columnSpacing = dims.chart.columnGapTight) },
            ),
            startAxis = rememberAmountAxis(p.report.currency, count = 3),
            bottomAxis = rememberPeriodAxis(),
        )
        val model = remember(p) {
            CartesianChartModel(
                listOf(ColumnCartesianLayerModel.build {
                    series(p.firstSeries)
                    series(p.secondSeries)
                }),
                MutableExtraStore().apply { this[LabelsKey] = p.labels },
            )
        }
        CartesianChartHost(
            chart = chart, model = model, modifier = Modifier
                .fillMaxWidth()
                .height(dims.chart.heightSmall)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
            LegendItem(income, R.string.feature_reports_ui_inflow)
            LegendItem(expense, R.string.feature_reports_ui_outflow)
        }
        NetFlowChart(p)
    }
}

/**
 * Securo 0.17's net cash-flow bars: each period's inflow minus outflow from the zero line, above it
 * in the income color for a surplus and below it in the expense color for a deficit.
 */
@Composable
private fun ColumnScope.NetFlowChart(p: ReportPresentation) {
    val dims = MaterialTheme.dims
    val income = SecuroTheme.extendedColors.income
    val expense = SecuroTheme.extendedColors.expense
    Text(
        stringResource(R.string.feature_reports_ui_net),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val chart = rememberCartesianChart(
        rememberColumnCartesianLayer(
            columnProvider = remember(income, expense) {
                ColumnCartesianLayer.ColumnProvider.series(
                    LineComponent(
                        Fill(income),
                        dims.chart.columnThin
                    ), LineComponent(Fill(expense), dims.chart.columnThin)
                )
            },
            columnCollectionSpacing = dims.chart.groupGapTight,
            mergeMode = remember { ColumnCartesianLayer.MergeMode.Stacked },
        ),
        startAxis = rememberAmountAxis(p.report.currency, count = 3),
        bottomAxis = rememberPeriodAxis(),
    )
    val model = remember(p) {
        val net =
            FloatArray(p.firstSeries.size) { p.firstSeries[it] - p.secondSeries.getOrElse(it) { 0f } }
        CartesianChartModel(
            // Surpluses and deficits as two series, so each keeps its own color.
            listOf(ColumnCartesianLayerModel.build {
                series(FloatArray(net.size) { net[it].coerceAtLeast(0f) })
                series(FloatArray(net.size) { net[it].coerceAtMost(0f) })
            }),
            MutableExtraStore().apply { this[LabelsKey] = p.labels },
        )
    }
    CartesianChartHost(
        chart = chart, model = model, modifier = Modifier
            .fillMaxWidth()
            .height(dims.chart.heightSmall)
    )
}
