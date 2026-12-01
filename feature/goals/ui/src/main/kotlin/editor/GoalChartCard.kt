package com.usesecuro.feature.goals.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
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
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.R as CoreUiR
import com.usesecuro.feature.goals.repositoryapi.Goal
import com.usesecuro.feature.goals.repositoryapi.GoalHistoryNote
import com.usesecuro.feature.goals.repositoryapi.GoalPace
import com.usesecuro.feature.goals.ui.R
import com.usesecuro.feature.goals.ui.previewGoal
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.math.BigDecimal
import java.time.format.DateTimeFormatter

/** The web's "History & projection" for a saved goal: what it had, and the line to its target. */
@Composable
internal fun GoalChartCard(goal: Goal, state: GoalChartState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    SecuroCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            Text(
                stringResource(R.string.feature_goals_ui_chart_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val data = when (state) {
                GoalChartState.Loading -> {
                    ShimmerLines(Modifier.fillMaxWidth())
                    return@Column
                }

                is GoalChartState.Failed -> {
                    Text(stringResource(R.string.feature_goals_ui_chart_failed), style = MaterialTheme.typography.bodySmall, color = secondary)
                    TextButton(onClick = onRetry) { Text(stringResource(CoreUiR.string.core_ui_retry)) }
                    state.data
                }

                is GoalChartState.Loaded -> {
                    state.note?.noteRes?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = secondary) }
                    state.data
                }
            } ?: return@Column
            if (LocalHideAmounts.current) {
                Text(stringResource(R.string.feature_goals_ui_chart_hidden), style = MaterialTheme.typography.bodyMedium, color = secondary)
            } else {
                GoalLines(goal, data)
            }
        }
    }
}

private val GoalHistoryNote.noteRes: Int?
    get() = when (this) {
        GoalHistoryNote.MISSING -> R.string.feature_goals_ui_chart_note_missing
        GoalHistoryNote.CURRENCY -> R.string.feature_goals_ui_chart_note_currency
        // A manual goal has no history to miss: the forecast says it all.
        GoalHistoryNote.MANUAL -> null
    }

@Composable
private fun ColumnScope.GoalLines(goal: Goal, data: GoalChartData) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val primary = MaterialTheme.colorScheme.primary
    val chart = rememberCartesianChart(
        rememberLineCartesianLayer(
            remember(primary, dims) {
                LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.Line(
                        fill = LineCartesianLayer.LineFill.single(Fill(primary)),
                        stroke = LineCartesianLayer.LineStroke.Continuous(dims.chart.lineThick),
                    ),
                    LineCartesianLayer.Line(
                        fill = LineCartesianLayer.LineFill.single(Fill(primary.copy(alpha = PROJECTION_ALPHA))),
                        stroke = LineCartesianLayer.LineStroke.Dashed(dims.chart.lineThick),
                    ),
                )
            },
            CartesianLayerRangeProvider.fitted(),
        ),
        startAxis = VerticalAxis.rememberStart(
            valueFormatter = remember(goal.target.currency, locale) {
                val format = compactAmountFormat(goal.target.currency, locale)
                CartesianValueFormatter { _, value -> format(value) }
            },
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            valueFormatter = remember { CartesianValueFormatter { context, value -> context.extraStore[LabelsKey].getOrElse(value.toInt()) { "" } } },
        ),
    )
    val model = remember(data, locale) {
        val labels = DateTimeFormatter.ofPattern("MMM yy", locale)
        CartesianChartModel(
            listOf(
                LineCartesianLayerModel.build {
                    series(data.actual.map { it?.toFloat() })
                    series(data.projected.map { it?.toFloat() })
                },
            ),
            MutableExtraStore().apply { this[LabelsKey] = data.dates.map { it.toJavaLocalDate().format(labels) } },
        )
    }
    val description = stringResource(R.string.feature_goals_ui_chart_description, goal.name, goal.target.currency.value)
    CartesianChartHost(
        chart = chart,
        model = model,
        modifier = Modifier.fillMaxWidth().height(dims.chart.heightMedium).semantics { contentDescription = description },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
        LegendItem(primary, stringResource(R.string.feature_goals_ui_chart_actual))
        LegendItem(
            primary.copy(alpha = PROJECTION_ALPHA),
            stringResource(if (data.projects) R.string.feature_goals_ui_chart_projected else R.string.feature_goals_ui_chart_current),
        )
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    val dims = MaterialTheme.dims
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Surface(Modifier.size(dims.chart.legendDot), shape = CircleShape, color = color) {}
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val LabelsKey = ExtraStore.Key<List<String>>()

/** The projection: the goal's color, fainter, so the history stands out. */
private const val PROJECTION_ALPHA = 0.6f

@PreviewLightDark
@Composable
private fun GoalChartCardPreview() {
    val goal = previewGoal("g1", "New car", "2000", "400", GoalPace.ON_TRACK, "car", "#4F46E5")
    val today = LocalDate(2026, 11, 30)
    val history = listOf(LocalDate(2026, 6, 1) to BigDecimal("100"), LocalDate(2026, 9, 1) to BigDecimal("400"))
    SecuroTheme {
        val withDate = goal.copy(targetDate = LocalDate(2027, 6, 1))
        GoalChartCard(
            withDate,
            GoalChartState.Loaded(goalChart(withDate, history, today), null),
            onRetry = {},
        )
    }
}
