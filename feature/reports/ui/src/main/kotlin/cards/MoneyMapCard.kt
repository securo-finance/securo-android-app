package com.usesecuro.feature.reports.ui

import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.format

/**
 * The web's money map (a Sankey diagram): income sources on the left flow through the period's cash
 * flow in the middle into expenses, investments and the surplus on the right. A deficit joins the left.
 */
@Composable
internal fun MoneyMapCard(p: ReportPresentation) {
    val dims = MaterialTheme.dims
    val map = p.moneyMap
    ReportCard(stringResource(R.string.feature_reports_ui_money_map)) {
        Text(
            stringResource(R.string.feature_reports_ui_money_map_caption),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (map == null) {
            Text(
                stringResource(R.string.feature_reports_ui_nothing_here),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@ReportCard
        }
        val colors = moneyMapColors()
        val kinds = remember(map) { (map.sources + map.targets).map { it.kind }.toSet() }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            if (MoneyMapKind.INCOME in kinds || MoneyMapKind.SURPLUS in kinds) LegendItem(
                colors.income,
                R.string.feature_reports_ui_income
            )
            if (MoneyMapKind.EXPENSE in kinds) LegendItem(
                colors.expense,
                R.string.feature_reports_ui_expenses
            )
            if (MoneyMapKind.INVESTMENT in kinds) LegendItem(
                colors.investment,
                R.string.feature_reports_ui_investments
            )
            if (MoneyMapKind.DEFICIT in kinds) LegendItem(
                colors.deficit,
                R.string.feature_reports_ui_deficit
            )
        }
        MoneyMapDiagram(map, colors)
    }
}

@Immutable
private class MoneyMapColors(
    val income: Color,
    val expense: Color,
    val investment: Color,
    val deficit: Color,
    val neutral: Color,
    val center: Color
) {
    fun of(kind: MoneyMapKind) = when (kind) {
        MoneyMapKind.INCOME, MoneyMapKind.SURPLUS -> income
        MoneyMapKind.EXPENSE -> expense
        MoneyMapKind.INVESTMENT -> investment
        MoneyMapKind.DEFICIT -> deficit
        MoneyMapKind.NEUTRAL -> neutral
    }
}

@Composable
private fun moneyMapColors(): MoneyMapColors {
    val extended = SecuroTheme.extendedColors
    val neutral = MaterialTheme.colorScheme.outline
    val center = MaterialTheme.colorScheme.onSurfaceVariant
    return remember(extended, neutral, center) {
        MoneyMapColors(
            extended.income,
            extended.expense,
            InvestmentColor,
            extended.warning,
            neutral,
            center
        )
    }
}

/** The web's investments color; the theme has no role for it. */
private val InvestmentColor = Color(0xFF0EA5E9)

/** A node's name and amount, as drawn next to its bar. */
private class NodeLabel(val name: String, val amount: String)

@Composable
private fun MoneyMapDiagram(map: MoneyMap, colors: MoneyMapColors) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current
    val nameFor = moneyMapNames()
    val labels = remember(map, locale, hideAmounts, nameFor) {
        fun label(node: MoneyMapNode) =
            NodeLabel(nameFor(node), if (hideAmounts) MASKED_AMOUNT else node.amount.format(locale))
        Triple(
            map.sources.map(::label),
            map.targets.map(::label),
            if (hideAmounts) MASKED_AMOUNT else map.total.format(locale)
        )
    }
    val centerName = stringResource(R.string.feature_reports_ui_cash_flow)
    val description = stringResource(
        R.string.feature_reports_ui_money_map_description,
        labels.first.joinToString { "${it.name} ${it.amount}" },
        labels.second.joinToString { "${it.name} ${it.amount}" },
    )
    val measurer = rememberTextMeasurer()
    val nameStyle = MaterialTheme.typography.labelMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.SemiBold
    )
    val amountStyle =
        MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    // Tall enough that every label gets its own line pair.
    val height = (MaterialTheme.dims.chart.moneyMapTop.value + maxOf(
        map.sources.size,
        map.targets.size
    ) * ROW_HEIGHT_DP).coerceAtLeast(MIN_HEIGHT_DP).dp

    Spacer(
        Modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .drawWithCache {
                val layout = layoutMoneyMap(map, size, density, dims.chart.moneyMapTop)
                val sourceText = labels.first.map {
                    measureLabel(
                        measurer,
                        it,
                        nameStyle,
                        amountStyle,
                        layout.labelWidth
                    )
                }
                val targetText = labels.second.map {
                    measureLabel(
                        measurer,
                        it,
                        nameStyle,
                        amountStyle,
                        layout.labelWidth
                    )
                }
                val centerText = measureLabel(
                    measurer,
                    NodeLabel(centerName, labels.third),
                    nameStyle,
                    amountStyle,
                    size.width / 2
                )
                val bands = layout.bands.map { band ->
                    val from = colors.of(band.kind)
                    val brush = if (band.incoming) {
                        Brush.horizontalGradient(
                            listOf(
                                from.copy(alpha = 0.35f),
                                from.copy(alpha = 0.25f)
                            ), band.x0, band.x1
                        )
                    } else {
                        Brush.horizontalGradient(
                            listOf(
                                colors.center.copy(alpha = 0.12f),
                                from.copy(alpha = 0.4f)
                            ), band.x0, band.x1
                        )
                    }
                    band.path() to brush
                }
                val sourceLabelYs = spreadLabels(
                    layout.sources.map { it.centerY },
                    sourceText.map { it.height },
                    size.height
                )
                val targetLabelYs = spreadLabels(
                    layout.targets.map { it.centerY },
                    targetText.map { it.height },
                    size.height
                )
                val gap = dims.chart.moneyMapGap.toPx()
                onDrawBehind {
                    bands.forEach { (path, brush) -> drawPath(path, brush) }
                    layout.sources.forEach {
                        drawRect(
                            colors.of(it.kind),
                            Offset(it.x, it.top),
                            Size(layout.nodeWidth, it.height)
                        )
                    }
                    layout.targets.forEach {
                        drawRect(
                            colors.of(it.kind),
                            Offset(it.x, it.top),
                            Size(layout.nodeWidth, it.height)
                        )
                    }
                    layout.center.forEach {
                        drawRect(
                            colors.of(it.kind),
                            Offset(it.x, it.top),
                            Size(layout.nodeWidth, it.height)
                        )
                    }
                    sourceText.forEachIndexed { i, text ->
                        text.draw(
                            this,
                            layout.nodeWidth + gap,
                            sourceLabelYs[i],
                            align = 0f
                        )
                    }
                    targetText.forEachIndexed { i, text ->
                        text.draw(
                            this,
                            size.width - layout.nodeWidth - gap,
                            targetLabelYs[i],
                            align = 1f
                        )
                    }
                    val centerX = layout.centerX + layout.nodeWidth / 2
                    centerText.draw(
                        this,
                        centerX,
                        layout.centerTop - centerText.height - gap / 2,
                        align = 0.5f
                    )
                }
            },
    )
}

/** Names for the nodes the app adds (surplus, deficit, other) and for uncategorized. */
@Composable
private fun moneyMapNames(): (MoneyMapNode) -> String {
    val surplus = stringResource(R.string.feature_reports_ui_surplus)
    val deficit = stringResource(R.string.feature_reports_ui_deficit)
    val other = stringResource(R.string.feature_reports_ui_other)
    val uncategorized = stringResource(R.string.feature_reports_ui_uncategorized)
    return remember(surplus, deficit, other, uncategorized) {
        { node ->
            when (node.key) {
                "surplus" -> surplus
                "deficit" -> deficit
                "other" -> other
                "uncategorized" -> uncategorized
                else -> node.label
            }
        }
    }
}

// --- Layout (pixels), computed once per data or size change ---

/** Room above the middle bar for its label. */

private class NodeRect(val kind: MoneyMapKind, val x: Float, val top: Float, val height: Float) {
    val centerY get() = top + height / 2
}

/** A flow from one bar to another: [top0]..[top0]+[thickness] at [x0] to [top1]..at [x1]. */
private class Band(
    val kind: MoneyMapKind,
    val incoming: Boolean,
    val x0: Float,
    val top0: Float,
    val x1: Float,
    val top1: Float,
    val thickness: Float
) {
    fun path() = Path().apply {
        val mid = (x0 + x1) / 2
        moveTo(x0, top0)
        cubicTo(mid, top0, mid, top1, x1, top1)
        lineTo(x1, top1 + thickness)
        cubicTo(mid, top1 + thickness, mid, top0 + thickness, x0, top0 + thickness)
        close()
    }
}

private class MoneyMapLayout(
    val nodeWidth: Float,
    val centerX: Float,
    val centerTop: Float,
    val labelWidth: Float,
    val sources: List<NodeRect>,
    val targets: List<NodeRect>,
    val center: List<NodeRect>,
    val bands: List<Band>,
)

private fun layoutMoneyMap(
    map: MoneyMap,
    size: Size,
    density: Float,
    topSpace: Dp
): MoneyMapLayout {
    val nodeWidth = NODE_WIDTH_DP * density
    val gap = NODE_GAP_DP * density
    val minHeight = 2f * density
    val top = topSpace.value * density
    val available = size.height - top
    val total = map.total.amount.toFloat().coerceAtLeast(MIN_TOTAL)
    fun values(nodes: List<MoneyMapNode>) =
        nodes.map { it.amount.amount.toFloat().coerceAtLeast(0f) }

    val sourceValues = values(map.sources)
    val targetValues = values(map.targets)
    // One scale for both columns, so a flow is as thick at both ends.
    val scale = minOf(
        (available - gap * (map.sources.size - 1).coerceAtLeast(0)) / total,
        (available - gap * (map.targets.size - 1).coerceAtLeast(0)) / total,
    ).coerceAtLeast(0f)

    fun column(nodes: List<MoneyMapNode>, values: List<Float>, x: Float): List<NodeRect> {
        val heights = values.map { it * scale }
        val columnHeight = heights.sum() + gap * (nodes.size - 1).coerceAtLeast(0)
        var y = top + (available - columnHeight) / 2
        return nodes.mapIndexed { i, node ->
            NodeRect(
                node.kind,
                x,
                y,
                heights[i].coerceAtLeast(minHeight)
            ).also { y += heights[i] + gap }
        }
    }

    val centerX = (size.width - nodeWidth) / 2
    val sources = column(map.sources, sourceValues, 0f)
    val targets = column(map.targets, targetValues, size.width - nodeWidth)
    val centerHeight = total * scale
    val centerTop = top + (available - centerHeight) / 2

    val bands = ArrayList<Band>(sources.size + targets.size)
    var inY = centerTop
    sources.forEachIndexed { i, node ->
        val thickness = sourceValues[i] * scale
        bands += Band(
            node.kind,
            incoming = true,
            x0 = nodeWidth,
            top0 = node.top,
            x1 = centerX,
            top1 = inY,
            thickness = thickness
        )
        inY += thickness
    }
    // The middle bar is split like the outflows, top to bottom.
    val center = ArrayList<NodeRect>(targets.size)
    var outY = centerTop
    targets.forEachIndexed { i, node ->
        val thickness = targetValues[i] * scale
        center += NodeRect(node.kind, centerX, outY, thickness)
        bands += Band(
            node.kind,
            incoming = false,
            x0 = centerX + nodeWidth,
            top0 = outY,
            x1 = node.x,
            top1 = node.top,
            thickness = thickness
        )
        outY += thickness
    }
    return MoneyMapLayout(
        nodeWidth,
        centerX,
        centerTop,
        labelWidth = centerX - nodeWidth - 16f * density,
        sources,
        targets,
        center,
        bands
    )
}

/**
 * Label tops centered on their nodes, pushed down so none overlap, then up if the last one would
 * leave the diagram (small nodes sit close together).
 */
private fun spreadLabels(centers: List<Float>, heights: List<Float>, bottom: Float): List<Float> {
    val tops = FloatArray(centers.size) { centers[it] - heights[it] / 2 }
    for (i in 1 until tops.size) tops[i] = maxOf(tops[i], tops[i - 1] + heights[i - 1])
    for (i in tops.indices.reversed()) {
        val limit = if (i == tops.lastIndex) bottom - heights[i] else tops[i + 1] - heights[i]
        tops[i] = minOf(tops[i], limit)
    }
    return tops.toList()
}

private class MeasuredLabel(val name: TextLayoutResult, val amount: TextLayoutResult) {
    val width get() = maxOf(name.size.width, amount.size.width).toFloat()
    val height get() = (name.size.height + amount.size.height).toFloat()

    /** Each line sits at [x]: [align] 0 starts it there, 0.5 centers it, 1 ends it there. */
    fun draw(scope: DrawScope, x: Float, top: Float, align: Float) {
        scope.drawText(name, topLeft = Offset(x - name.size.width * align, top))
        scope.drawText(
            amount,
            topLeft = Offset(x - amount.size.width * align, top + name.size.height)
        )
    }
}

private fun measureLabel(
    measurer: TextMeasurer,
    label: NodeLabel,
    nameStyle: TextStyle,
    amountStyle: TextStyle,
    maxWidth: Float
): MeasuredLabel {
    val constraints = Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(1))
    return MeasuredLabel(
        measurer.measure(
            label.name,
            nameStyle,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = constraints
        ),
        measurer.measure(
            label.amount,
            amountStyle,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = constraints
        ),
    )
}

/** Height per node row, and the least the map takes. */
private const val ROW_HEIGHT_DP = 38f
private const val MIN_HEIGHT_DP = 340f

/** Node bars and the space between them. */
private const val NODE_WIDTH_DP = 10f
private const val NODE_GAP_DP = 8f

/** Keeps the scale finite when nothing came in or went out. */
private const val MIN_TOTAL = 0.01f
