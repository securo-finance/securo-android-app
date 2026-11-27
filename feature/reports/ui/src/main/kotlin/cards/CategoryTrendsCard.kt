package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberLineCartesianLayer
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.money.MoneyText

/**
 * The web's "Category trends", one category per row instead of a grid: name, total for the period
 * and a sparkline of its amount per period. Shows the largest [CategoryTrendsCollapsed] until expanded.
 */
@Composable
internal fun CategoryTrendsCard(presentation: ReportPresentation) {
    val views = listOf(
        CompositionView.EXPENSES,
        CompositionView.INCOME
    ).filter { it in presentation.categoryTrends }
    var view by rememberSaveable { mutableStateOf(CompositionView.EXPENSES) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val shown = view.takeIf { it in views } ?: views.first()
    val rows = presentation.categoryTrends.getValue(shown)

    ReportCard(stringResource(R.string.feature_reports_ui_category_trends)) {
        if (views.size > 1) ViewSelector(views, shown, onSelect = { view = it })
        (if (expanded) rows else rows.take(CategoryTrendsCollapsed)).forEach { row ->
            // Only the trend: rows don't open the category's transactions.
            key(shown, row.key) { CategoryTrendItem(row) }
        }
        if (rows.size > CategoryTrendsCollapsed) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    if (expanded) stringResource(R.string.feature_reports_ui_show_fewer) else stringResource(
                        R.string.feature_reports_ui_show_all,
                        rows.size
                    )
                )
            }
        }
    }
}

private const val CategoryTrendsCollapsed = 6

@Composable
private fun CategoryTrendItem(row: CategoryTrendRow) {
    val dims = MaterialTheme.dims
    val color = parseCategoryColor(row.color) ?: MaterialTheme.colorScheme.outline
    val label = itemLabel(row.key, row.label)
    val description = stringResource(
        R.string.feature_reports_ui_category_trend_description,
        label,
        hiddenOr(row.total)
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Column(
            Modifier.padding(
                start = dims.spacing.m,
                top = dims.spacing.m,
                end = dims.spacing.m,
                bottom = dims.spacing.xs
            ), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Dot(color)
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            MoneyText(
                row.total,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Sparkline(row.values, color)
        }
    }
}

/** A bare line with a fading area under it: no axes, no marker. */
@Composable
private fun Sparkline(values: FloatArray, color: Color) {
    val dims = MaterialTheme.dims
    val chart = rememberCartesianChart(
        rememberLineCartesianLayer(remember(color) {
            LineCartesianLayer.LineProvider.series(
                smoothLine(color, dims.chart.line, areaAlpha = 0.3f)
            )
        }),
    )
    val model = remember(values) {
        CartesianChartModel(
            listOf(LineCartesianLayerModel.build { series(values) }),
            MutableExtraStore()
        )
    }
    CartesianChartHost(
        chart = chart, model = model, modifier = Modifier
            .fillMaxWidth()
            .height(dims.chart.sparklineHeight)
    )
}
