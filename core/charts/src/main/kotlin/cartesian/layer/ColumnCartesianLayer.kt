package com.usesecuro.core.charts.cartesian.layer

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usesecuro.core.charts.cartesian.CartesianDrawingContext
import com.usesecuro.core.charts.cartesian.data.CartesianChartRanges
import com.usesecuro.core.charts.cartesian.data.CartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.marker.CartesianMarker
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.LineComponent
import com.usesecuro.core.charts.common.currentChartTheme
import com.usesecuro.core.charts.common.data.ExtraStore

/**
 * Series drawn as columns, side by side ([MergeMode.Grouped]) or on top of each other
 * ([MergeMode.Stacked]). Mirrors Vico's `ColumnCartesianLayer`. Columns shrink to fit when there
 * are many x values, keeping at least [columnCollectionSpacing] between groups.
 */
class ColumnCartesianLayer internal constructor(
    val columnProvider: ColumnProvider,
    val columnCollectionSpacing: Dp,
    val mergeMode: MergeMode,
    override val rangeProvider: CartesianLayerRangeProvider,
) : CartesianLayer() {

    override val usesSegments: Boolean get() = true

    override fun accepts(model: CartesianLayerModel) = model is ColumnCartesianLayerModel

    override fun dataYRange(model: CartesianLayerModel): ClosedFloatingPointRange<Double>? = when (mergeMode) {
        is MergeMode.Grouped -> model.series.finiteRange()
        MergeMode.Stacked -> {
            val (positive, negative) = stackTotals(model)
            listOf(positive, negative).finiteRange()
        }
    }

    /** Per series: tops in `[0, n)`, bottoms in `[n, 2n)`. */
    override fun drawingValues(model: CartesianLayerModel, ranges: CartesianChartRanges, baseline: Float): Array<FloatArray> {
        val series = model.series
        val count = series.size
        val xCount = model.xCount
        val out = Array(count * 2) { FloatArray(xCount) { Float.NaN } }
        when (mergeMode) {
            is MergeMode.Grouped -> for (s in 0 until count) {
                for (i in series[s].indices) {
                    val value = series[s][i]
                    if (value.isNaN()) continue
                    out[s][i] = ranges.normalize(value)
                    out[count + s][i] = baseline
                }
            }
            MergeMode.Stacked -> {
                val positive = FloatArray(xCount)
                val negative = FloatArray(xCount)
                for (s in 0 until count) {
                    for (i in series[s].indices) {
                        val value = series[s][i]
                        if (value.isNaN()) continue
                        val stack = if (value >= 0f) positive else negative
                        out[count + s][i] = ranges.normalize(stack[i])
                        stack[i] += value
                        out[s][i] = ranges.normalize(stack[i])
                    }
                }
            }
        }
        return out
    }

    override fun draw(context: CartesianDrawingContext, model: CartesianLayerModel, values: Array<FloatArray>) {
        val scope = context.scope
        val count = values.size / 2
        if (count == 0) return
        val density = scope.density
        val spacing = when (mergeMode) {
            is MergeMode.Grouped -> mergeMode.columnSpacing.value * density
            MergeMode.Stacked -> 0f
        }
        val thicknesses = FloatArray(count) { columnProvider.getColumn(it, context.extraStore).thickness.value * density }
        val natural = when (mergeMode) {
            is MergeMode.Grouped -> thicknesses.sum() + spacing * (count - 1)
            MergeMode.Stacked -> thicknesses.max()
        }
        val available = (context.xSpacing - columnCollectionSpacing.value * density).coerceAtLeast(1f)
        val scale = if (natural > available) available / natural else 1f
        for (i in 0 until context.xCount) {
            val center = context.xAt(i)
            var x = center - natural * scale / 2
            for (s in 0 until count) {
                val column = columnProvider.getColumn(s, context.extraStore)
                val thickness = thicknesses[s] * scale
                val top = values[s].getOrNull(i) ?: Float.NaN
                val bottom = values[count + s].getOrNull(i) ?: Float.NaN
                val columnX = if (mergeMode is MergeMode.Grouped) x + thickness / 2 else center
                if (!top.isNaN() && !bottom.isNaN()) {
                    column.drawVertical(scope, columnX, context.yAt(top), context.yAt(bottom), thickness)
                }
                if (mergeMode is MergeMode.Grouped) x += thickness + spacing * scale
            }
        }
    }

    override fun addMarkerEntries(
        context: CartesianDrawingContext,
        model: CartesianLayerModel,
        values: Array<FloatArray>,
        index: Int,
        out: MutableList<CartesianMarker.Target.Entry>,
    ) {
        val count = values.size / 2
        for (s in 0 until count) {
            val raw = model.series[s].getOrNull(index) ?: continue
            if (raw.isNaN()) continue
            out += CartesianMarker.Target.Entry(
                seriesIndex = s,
                value = raw.toDouble(),
                color = columnProvider.getColumn(s, context.extraStore).fill.representativeColor,
                canvasY = context.yAt(values[s][index]),
                showsIndicator = false,
            )
        }
    }

    private fun stackTotals(model: CartesianLayerModel): Pair<FloatArray, FloatArray> {
        val positive = FloatArray(model.xCount)
        val negative = FloatArray(model.xCount)
        model.series.forEach { series ->
            series.forEachIndexed { i, value ->
                if (value.isNaN()) return@forEachIndexed
                if (value >= 0f) positive[i] += value else negative[i] += value
            }
        }
        return positive to negative
    }

    sealed class MergeMode {
        /** Side by side, [columnSpacing] apart. */
        class Grouped(val columnSpacing: Dp = 8.dp) : MergeMode()

        /** On top of each other; negative values stack downwards. */
        data object Stacked : MergeMode()
    }

    /** Picks the column of each series. Mirrors Vico's `ColumnCartesianLayer.ColumnProvider`. */
    fun interface ColumnProvider {
        fun getColumn(seriesIndex: Int, extraStore: ExtraStore): LineComponent

        companion object {
            fun series(vararg columns: LineComponent): ColumnProvider = series(columns.toList())

            fun series(columns: List<LineComponent>): ColumnProvider {
                require(columns.isNotEmpty()) { "At least one column is needed" }
                return ColumnProvider { index, _ -> columns[index % columns.size] }
            }
        }
    }

    companion object
}

/** Default columns: theme colors, rounded tops. */
@Composable
fun rememberColumnCartesianLayer(
    columnProvider: ColumnCartesianLayer.ColumnProvider = defaultColumnProvider(),
    columnCollectionSpacing: Dp = 16.dp,
    mergeMode: ColumnCartesianLayer.MergeMode = ColumnCartesianLayer.MergeMode.Grouped(),
    rangeProvider: CartesianLayerRangeProvider = CartesianLayerRangeProvider.auto(),
): ColumnCartesianLayer = remember(columnProvider, columnCollectionSpacing, mergeMode, rangeProvider) {
    ColumnCartesianLayer(columnProvider, columnCollectionSpacing, mergeMode, rangeProvider)
}

@Composable
private fun defaultColumnProvider(): ColumnCartesianLayer.ColumnProvider {
    val colors = currentChartTheme().columnCartesianLayerColors
    return remember(colors) {
        ColumnCartesianLayer.ColumnProvider.series(
            colors.map { LineComponent(Fill(it), thickness = 12.dp, shape = RoundedCornerShape(topStartPercent = 40, topEndPercent = 40)) },
        )
    }
}
