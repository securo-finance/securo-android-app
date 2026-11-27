package com.usesecuro.core.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * Figures side by side in equal columns ("Members | Accounts | Transactions | Created"). When one
 * of them doesn't fit its column (a large font or display size, a narrow phone, a long language),
 * they go two per row, then one per row, instead of squeezing or wrapping inside each column.
 */
@Composable
fun BalancedRow(
    horizontalSpacing: Dp,
    verticalSpacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        balanced(
            measurables,
            constraints,
            horizontalSpacing.roundToPx(),
            verticalSpacing.roundToPx()
        )
    }
}

private fun MeasureScope.balanced(
    measurables: List<Measurable>,
    constraints: Constraints,
    gap: Int,
    rowGap: Int
): MeasureResult {
    val count = measurables.size
    if (count == 0) return layout(0, 0) {}
    val widest = measurables.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
    val bounded = constraints.hasBoundedWidth
    val columns = if (bounded) {
        listOf(count, (count + 1) / 2, 1).distinct()
            .firstOrNull { (constraints.maxWidth - gap * (it - 1)) / it >= widest } ?: 1
    } else {
        count
    }
    val cellWidth = if (bounded) (constraints.maxWidth - gap * (columns - 1)) / columns else widest
    val placeables =
        measurables.map { it.measure(Constraints(maxWidth = cellWidth.coerceAtLeast(0))) }
    val rows = placeables.chunked(columns)
    val rowHeights = rows.map { row -> row.maxOf { it.height } }
    val height = rowHeights.sum() + rowGap * (rows.size - 1)
    val width = if (bounded) constraints.maxWidth else cellWidth * columns + gap * (columns - 1)
    return layout(width, height) {
        var y = 0
        rows.forEachIndexed { index, row ->
            row.forEachIndexed { column, placeable ->
                placeable.placeRelative(
                    column * (cellWidth + gap),
                    y
                )
            }
            y += rowHeights[index] + rowGap
        }
    }
}
