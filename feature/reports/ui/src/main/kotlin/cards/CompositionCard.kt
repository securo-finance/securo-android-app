package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.format.percentColumnWidth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.pie.PieChart
import com.usesecuro.core.charts.pie.PieChartHost
import com.usesecuro.core.charts.pie.PieChartModel
import com.usesecuro.core.charts.pie.PieSize
import com.usesecuro.core.charts.pie.rememberPieChart
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.ChartMoneyText
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.reports.repositoryapi.ReportType
import java.math.BigDecimal

/**
 * What the report is made of, as a donut and a list. Cash flow's "Net" view is the web's double ring:
 * expected income and expenses inside, their categories outside, the net cash flow in the middle.
 */
@Composable
internal fun CompositionCard(
    presentation: ReportPresentation,
    type: ReportType,
    view: CompositionView,
    onSelectView: (CompositionView) -> Unit,
) {
    val views = compositionViewsFor(type)
    val shown = view.takeIf { it in views } ?: views.first()
    val shares = presentation.composition[shown].orEmpty()
    val net = presentation.cashFlowNet.takeIf { shown == CompositionView.NET }
    ReportCard(stringResource(R.string.feature_reports_ui_composition)) {
        ViewSelector(views, shown, onSelectView)
        if (shares.isEmpty() && net?.flows.isNullOrEmpty()) {
            Text(
                stringResource(R.string.feature_reports_ui_nothing_here),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            CompositionContent(shares, net)
        }
    }
}

@Composable
private fun CompositionContent(
    shares: List<CompositionShare>,
    net: CashFlowNet?,
) {
    val dims = MaterialTheme.dims
    val fallback = MaterialTheme.colorScheme.outline
    val colors =
        remember(shares, fallback) { shares.map { parseCategoryColor(it.item.color) ?: fallback } }
    val flows = net?.flows.orEmpty()
    val flowColors =
        remember(flows, fallback) { flows.map { parseCategoryColor(it.item.color) ?: fallback } }
    val total =
        remember(shares) { shares.firstOrNull()?.amount?.copy(amount = shares.fold(BigDecimal.ZERO) { sum, s -> sum + s.amount.amount }) }

    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            val center: @Composable () -> Unit = {
                // Display only: the middle always shows the total (or the cash flow's net).
                CenterLabel(
                    label = stringResource(if (net != null) R.string.feature_reports_ui_cash_flow else R.string.feature_reports_ui_total),
                    amount = net?.net ?: total,
                )
            }
            Donut(
                shares,
                colors,
                size = dims.chart.donutLarge,
                hole = if (net != null) 0.8f else 0.66f,
            ) {
                if (net == null) {
                    center()
                } else {
                    Donut(
                        flows,
                        flowColors,
                        size = dims.chart.donutSmall,
                        hole = 0.84f,
                    ) {
                        center()
                    }
                }
            }
        }
        flows.forEachIndexed { index, flow ->
            ShareRow(
                flow,
                flowColors[index],
                label = breakdownLabel(flow.item.key, flow.item.label)
            )
        }
        shares.forEachIndexed { index, share ->
            ShareRow(share, colors[index], label = shareLabel(share, mixed = net != null))
        }
    }
}

/** One ring; [hole] is the inner diameter as a fraction of [size]. Empty shares draw nothing. */
@Composable
private fun Donut(
    shares: List<CompositionShare>,
    colors: List<Color>,
    size: Dp,
    hole: Float,
    content: @Composable () -> Unit,
) {
    val dims = MaterialTheme.dims
    val pie = rememberPieChart(
        sliceProvider = remember(colors) {
            PieChart.SliceProvider.series(colors.map {
                PieChart.Slice(
                    Fill(it)
                )
            })
        },
        spacing = dims.chart.sliceGapThin,
        innerSize = remember(hole) { PieSize.Inner.fraction(hole) },
    )
    val model =
        remember(shares) { PieChartModel(FloatArray(shares.size) { shares[it].share.toFloat() }) }
    PieChartHost(
        chart = pie,
        model = model,
        modifier = Modifier.size(size),
    ) { content() }
}

/** With income and expenses together ([mixed]), the two estimate items say which one they are. */
@Composable
@ReadOnlyComposable
private fun shareLabel(share: CompositionShare, mixed: Boolean): String = when {
    mixed && share.item.key == "baseline" && share.item.group == "income" -> stringResource(R.string.feature_reports_ui_baseline_income)
    mixed && share.item.key == "baseline" -> stringResource(R.string.feature_reports_ui_baseline_expenses)
    else -> itemLabel(share.item.key, share.item.label)
}

@Composable
private fun CenterLabel(label: String, amount: Money?) {
    val dims = MaterialTheme.dims
    Column(
        Modifier.widthIn(max = dims.chart.centerLabelSmall),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        amount?.let { ChartMoneyText(it, style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun ShareRow(
    share: CompositionShare,
    color: Color,
    label: String,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    // The widest percentage ("100%"), so every row's percentage sits in the same column.
    val style = MaterialTheme.typography.bodyMedium
    val percentWidth = percentColumnWidth(style)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = dims.spacing.xsPlus),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Dot(color)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        MoneyText(share.amount, style = style)
        Text(
            formatPercent(share.share, locale),
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = percentWidth),
        )
    }
}
