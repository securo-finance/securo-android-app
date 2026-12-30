package com.usesecuro.core.charts.cartesian.layer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Path
import com.usesecuro.core.charts.cartesian.CartesianDrawingContext
import com.usesecuro.core.charts.cartesian.data.CartesianChartRanges
import com.usesecuro.core.charts.cartesian.data.CartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.RangeCartesianLayerModel
import com.usesecuro.core.charts.cartesian.marker.CartesianMarker
import com.usesecuro.core.charts.common.Fill

/**
 * Filled bands between a lower and an upper series ([RangeCartesianLayerModel]), such as the middle
 * 50% of past months behind a median line. Vico has no such layer; it follows [LineCartesianLayer]'s
 * conventions so the two line up: the same [LineCartesianLayer.Interpolator] (give both the same one
 * so the band's edges follow the line's curve), `NaN` as a gap, and values normalized the same way.
 *
 * The band shows no marker entries of its own: a marker formatter can read the exact values from the
 * model's extras.
 */
class RangeAreaCartesianLayer internal constructor(
    val fill: Fill,
    val interpolator: LineCartesianLayer.Interpolator,
    override val rangeProvider: CartesianLayerRangeProvider,
) : CartesianLayer() {

    private val path = Path()

    override fun accepts(model: CartesianLayerModel) = model is RangeCartesianLayerModel

    override fun dataYRange(model: CartesianLayerModel) = model.series.finiteRange()

    override fun drawingValues(model: CartesianLayerModel, ranges: CartesianChartRanges, baseline: Float) =
        Array(model.series.size) { series -> model.series[series].let { y -> FloatArray(y.size) { ranges.normalize(y[it]) } } }

    override fun draw(context: CartesianDrawingContext, model: CartesianLayerModel, values: Array<FloatArray>) {
        val bounds = context.layerBounds
        val brush = fill.brush(bounds.top, bounds.bottom)
        for (band in 0 until values.size / 2) {
            val lower = values[band * 2]
            val upper = values[band * 2 + 1]
            path.rewind()
            for (segment in bandSegments(lower, upper)) addSegment(context, lower, upper, segment)
            if (path.isEmpty) continue
            if (brush == null) context.scope.drawPath(path, fill.color) else context.scope.drawPath(path, brush)
        }
    }

    /** Along the upper edge, then back along the lower one, so both edges get the same curve. */
    private fun addSegment(context: CartesianDrawingContext, lower: FloatArray, upper: FloatArray, segment: IntRange) {
        val height = context.layerBounds.height
        path.moveTo(context.xAt(segment.first), context.yAt(upper[segment.first]))
        for (index in segment.first + 1..segment.last) {
            interpolator.connect(
                path,
                context.xAt(index - 1), context.yAt(upper[index - 1]),
                context.xAt(index), context.yAt(upper[index]),
                height,
            )
        }
        path.lineTo(context.xAt(segment.last), context.yAt(lower[segment.last]))
        for (index in segment.last - 1 downTo segment.first) {
            interpolator.connect(
                path,
                context.xAt(index + 1), context.yAt(lower[index + 1]),
                context.xAt(index), context.yAt(lower[index]),
                height,
            )
        }
        path.close()
    }

    override fun addMarkerEntries(
        context: CartesianDrawingContext,
        model: CartesianLayerModel,
        values: Array<FloatArray>,
        index: Int,
        out: MutableList<CartesianMarker.Target.Entry>,
    ) = Unit

    companion object
}

/**
 * The runs of x positions where both edges have a value, each at least two long: a single day has
 * no width to fill.
 */
internal fun bandSegments(lower: FloatArray, upper: FloatArray): List<IntRange> {
    val segments = mutableListOf<IntRange>()
    val size = minOf(lower.size, upper.size)
    var start = -1
    for (index in 0..size) {
        val present = index < size && !lower[index].isNaN() && !upper[index].isNaN()
        if (present && start < 0) {
            start = index
        } else if (!present && start >= 0) {
            if (index - 1 > start) segments += start until index
            start = -1
        }
    }
    return segments
}

/** Bands filled with [fill]; pass the [interpolator] of the line drawn with them. */
@Composable
fun rememberRangeAreaCartesianLayer(
    fill: Fill,
    interpolator: LineCartesianLayer.Interpolator = LineCartesianLayer.Interpolator.Sharp,
    rangeProvider: CartesianLayerRangeProvider = CartesianLayerRangeProvider.auto(),
): RangeAreaCartesianLayer = remember(fill, interpolator, rangeProvider) { RangeAreaCartesianLayer(fill, interpolator, rangeProvider) }
