package com.usesecuro.core.charts.cartesian.layer

import com.usesecuro.core.charts.cartesian.CartesianDrawingContext
import com.usesecuro.core.charts.cartesian.data.CartesianChartRanges
import com.usesecuro.core.charts.cartesian.data.CartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.marker.CartesianMarker

/**
 * One kind of data drawn on the shared axes (lines, columns). Mirrors Vico's `CartesianLayer`:
 * a layer turns its model into normalized drawing values, which the host interpolates between
 * updates, then draws them.
 */
abstract class CartesianLayer internal constructor() {
    abstract val rangeProvider: CartesianLayerRangeProvider

    internal abstract fun accepts(model: CartesianLayerModel): Boolean

    /** Columns occupy a slot around each x. */
    internal open val usesSegments: Boolean get() = false

    /** The data's y bounds before [rangeProvider]; `null` without finite values. */
    internal abstract fun dataYRange(model: CartesianLayerModel): ClosedFloatingPointRange<Double>?

    /** Values normalized to [ranges] (0 = bottom, 1 = top), in the layout [draw] expects. */
    internal abstract fun drawingValues(model: CartesianLayerModel, ranges: CartesianChartRanges, baseline: Float): Array<FloatArray>

    internal abstract fun draw(context: CartesianDrawingContext, model: CartesianLayerModel, values: Array<FloatArray>)

    internal abstract fun addMarkerEntries(
        context: CartesianDrawingContext,
        model: CartesianLayerModel,
        values: Array<FloatArray>,
        index: Int,
        out: MutableList<CartesianMarker.Target.Entry>,
    )
}

internal fun CartesianChartRanges.normalize(value: Float): Float =
    if (value.isNaN()) Float.NaN else ((value - minY) / yLength).toFloat()

/** Min and max over finite values, or `null`. */
internal fun Iterable<FloatArray>.finiteRange(): ClosedFloatingPointRange<Double>? {
    var min = Double.POSITIVE_INFINITY
    var max = Double.NEGATIVE_INFINITY
    for (array in this) {
        for (value in array) {
            if (value.isNaN()) continue
            if (value < min) min = value.toDouble()
            if (value > max) max = value.toDouble()
        }
    }
    return if (min <= max) min..max else null
}
