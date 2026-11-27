package com.usesecuro.core.charts.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.rememberColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

private val ThemedIncome = listOf(3200, 3400, 3100, 3600)
private val ThemedExpenses = listOf(2400, 2900, 2600, 3100)

@PreviewLightDark
@Composable
private fun ProvideChartThemePreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val colors = SecuroTheme.extendedColors
            ProvideChartTheme(rememberM3ChartTheme(columnCartesianLayerColors = listOf(colors.income, colors.expense))) {
                val chart = rememberCartesianChart(
                    rememberColumnCartesianLayer(),
                    startAxis = VerticalAxis.rememberStart(),
                    bottomAxis = HorizontalAxis.rememberBottom(),
                )
                val model = remember {
                    CartesianChartModel(
                        ColumnCartesianLayerModel.build {
                            series(ThemedIncome)
                            series(ThemedExpenses)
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
}
