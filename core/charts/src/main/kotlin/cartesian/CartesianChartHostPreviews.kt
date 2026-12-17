package com.usesecuro.core.charts.cartesian

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianChartModelProducer
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.RangeCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberRangeAreaCartesianLayer
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.cartesian.data.columnModel
import com.usesecuro.core.charts.cartesian.layer.rememberColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.marker.rememberDefaultCartesianMarker
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.theme.CHART_BAND_ALPHA
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

private val SampleIncome = listOf(3200, 3400, 3100, 3600, 3300, 3800)
private val SampleExpenses = listOf(2400, 2900, 2600, 3100, 2700, 2500)
private val SampleBalance = listOf(1200, 1500, 1350, 1900, 2100, 2600)
private val SampleBandLower = listOf(-200, 300, 500, 900, 1300, 1700)
private val SampleBandUpper = listOf(400, 900, 1400, 2000, 2400, 2900)
private val SampleMedian = listOf(100, 600, 950, 1450, 1850, 2300)

@PreviewLightDark
@Composable
private fun CartesianChartHostColumnsPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val chart = rememberCartesianChart(
                rememberColumnCartesianLayer(),
                startAxis = VerticalAxis.rememberStart(),
                bottomAxis = HorizontalAxis.rememberBottom(),
            )
            val model = remember {
                CartesianChartModel(
                    ColumnCartesianLayerModel.build {
                        series(SampleIncome)
                        series(SampleExpenses)
                    },
                )
            }
            CartesianChartHost(
                chart = chart,
                model = model,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dims.spacing.l)
                    .height(dims.chart.heightCompact),
                animationSpec = null,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun CartesianChartHostLinePreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val chart = rememberCartesianChart(
                rememberLineCartesianLayer(),
                startAxis = VerticalAxis.rememberStart(),
                bottomAxis = HorizontalAxis.rememberBottom(),
                marker = rememberDefaultCartesianMarker(),
            )
            val model = remember { CartesianChartModel(LineCartesianLayerModel.build { series(SampleBalance) }) }
            CartesianChartHost(
                chart = chart,
                model = model,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dims.spacing.l)
                    .height(dims.chart.heightCompact),
                animationSpec = null,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun CartesianChartHostProducerPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val chart = rememberCartesianChart(
                rememberColumnCartesianLayer(),
                startAxis = VerticalAxis.rememberStart(),
                bottomAxis = HorizontalAxis.rememberBottom(),
            )
            val producer = remember { CartesianChartModelProducer() }
            LaunchedEffect(producer) { producer.runTransaction { columnModel { series(SampleExpenses) } } }
            CartesianChartHost(
                chart = chart,
                modelProducer = producer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dims.spacing.l)
                    .height(dims.chart.heightCompact),
                animationSpec = null,
                placeholder = { ShimmerBlock(Modifier.matchParentSize()) },
            )
        }
    }
}

/** Right-to-left: the first month on the right, the value axis on the right edge. */
@PreviewLightDark
@Composable
private fun CartesianChartHostRtlPreview() {
    SecuroTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface {
                val dims = MaterialTheme.dims
                val chart = rememberCartesianChart(
                    rememberColumnCartesianLayer(),
                    rememberLineCartesianLayer(),
                    startAxis = VerticalAxis.rememberStart(),
                    bottomAxis = HorizontalAxis.rememberBottom(),
                    marker = rememberDefaultCartesianMarker(),
                )
                val model = remember {
                    CartesianChartModel(
                        ColumnCartesianLayerModel.build { series(SampleExpenses) },
                        LineCartesianLayerModel.build { series(SampleIncome) },
                    )
                }
                CartesianChartHost(
                    chart = chart,
                    model = model,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(dims.spacing.l)
                        .height(dims.chart.heightCompact),
                    animationSpec = null,
                )
            }
        }
    }
}

/** A band (the middle 50% of past months) behind its median and the current line. */
@PreviewLightDark
@Composable
private fun CartesianChartHostBandPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val interpolator = remember { LineCartesianLayer.Interpolator.cubic() }
            val band = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = CHART_BAND_ALPHA)
            val chart = rememberCartesianChart(
                rememberRangeAreaCartesianLayer(remember(band) { Fill(band) }, interpolator),
                rememberLineCartesianLayer(),
                startAxis = VerticalAxis.rememberStart(),
                bottomAxis = HorizontalAxis.rememberBottom(),
            )
            val model = remember {
                CartesianChartModel(
                    RangeCartesianLayerModel.build { band(SampleBandLower, SampleBandUpper) },
                    LineCartesianLayerModel.build {
                        series(SampleBalance)
                        series(SampleMedian)
                    },
                )
            }
            CartesianChartHost(
                chart = chart,
                model = model,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dims.spacing.l)
                    .height(dims.chart.heightMedium),
            )
        }
    }
}
