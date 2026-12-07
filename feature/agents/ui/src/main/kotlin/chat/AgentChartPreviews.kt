package com.usesecuro.feature.agents.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

internal val previewIncomeChart = AgentChartSpec(
    kind = AgentChartSpec.Kind.LINE,
    title = "Income vs expenses",
    subtitle = "Last 6 months",
    currency = "BRL",
    labels = listOf("Jul", "Aug", "Sep", "Oct", "Nov", "Dec"),
    series = listOf(
        AgentChartSpec.Series("Income", null, listOf(8200.0, 8200.0, 8650.0, 8200.0, 9100.0, 8400.0)),
        AgentChartSpec.Series("Expenses", null, listOf(6100.0, 7300.0, 6800.0, 7900.0, 6400.0, 5200.0)),
    ),
)

internal val previewCategoryChart = AgentChartSpec(
    kind = AgentChartSpec.Kind.PIE,
    title = "Where December went",
    subtitle = null,
    currency = "BRL",
    labels = listOf("Housing", "Groceries", "Restaurants", "Transport"),
    series = listOf(AgentChartSpec.Series(null, null, listOf(2400.0, 1284.9, 486.3, 310.0))),
)

internal val previewBarChart = AgentChartSpec(
    kind = AgentChartSpec.Kind.BAR,
    title = "Groceries by store",
    subtitle = null,
    currency = "BRL",
    labels = listOf("Pão de Açúcar", "Feira", "Hortifruti"),
    series = listOf(AgentChartSpec.Series(null, null, listOf(642.1, 388.0, 254.8))),
)

@PreviewLightDark
@Composable
private fun AgentChartCardPreview() {
    SecuroTheme {
        Surface {
            Column(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l),
            ) {
                AgentChartCard(previewIncomeChart)
                AgentChartCard(previewBarChart)
                AgentChartCard(previewCategoryChart)
                ChartPlaceholder()
            }
        }
    }
}
