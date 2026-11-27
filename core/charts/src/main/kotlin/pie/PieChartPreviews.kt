package com.usesecuro.core.charts.pie

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

private val SampleSlices = floatArrayOf(45f, 25f, 18f, 12f)
private val SampleSliceValues = listOf(40, 30, 20, 10)

@PreviewLightDark
@Composable
private fun PieChartHostDonutPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val model = remember { PieChartModel(SampleSlices) }
            PieChartHost(
                chart = rememberPieChart(spacing = dims.chart.sliceGap),
                model = model,
                modifier = Modifier
                    .padding(dims.spacing.l)
                    .size(dims.chart.donutCompact),
                selectedIndex = 0,
                animationSpec = null,
            ) {
                Text("Total", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun PieChartHostProducerPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val producer = remember { PieChartModelProducer() }
            LaunchedEffect(producer) { producer.runTransaction { pieModel { series(SampleSliceValues) } } }
            PieChartHost(
                chart = rememberPieChart(innerSize = PieSize.Inner.Zero),
                modelProducer = producer,
                modifier = Modifier
                    .padding(dims.spacing.l)
                    .size(dims.chart.donutCompact),
                animationSpec = null,
                placeholder = { ShimmerBlock(Modifier.matchParentSize()) },
            )
        }
    }
}

/** Right-to-left: mirrored, so the slices run counterclockwise from the top. */
@PreviewLightDark
@Composable
private fun PieChartHostRtlPreview() {
    SecuroTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface {
                val dims = MaterialTheme.dims
                val model = remember { PieChartModel(SampleSlices) }
                PieChartHost(
                    chart = rememberPieChart(spacing = dims.chart.sliceGap),
                    model = model,
                    modifier = Modifier
                        .padding(dims.spacing.l)
                        .size(dims.chart.donutCompact),
                    selectedIndex = 0,
                    animationSpec = null,
                )
            }
        }
    }
}
