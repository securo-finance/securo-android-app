package com.usesecuro.core.charts.common

/**
 * Animates series of normalized values from what is on screen to a new target, like Vico's
 * drawing-model interpolators: values are matched by series and index, new ones grow from the
 * [baseline], `NaN` (a gap) switches at once.
 *
 * Interpolation happens in the draw phase into preallocated arrays: an animation frame costs a
 * few float operations per point and no allocation, and never recomposes.
 */
internal class ValueTransition {
    private var from: Array<FloatArray> = emptyArray()
    private var to: Array<FloatArray> = emptyArray()
    private var current: Array<FloatArray> = emptyArray()

    val isEmpty: Boolean get() = to.isEmpty()

    /** The end values of the transition. */
    val target: Array<FloatArray> get() = to

    /** Starts from what [values] shows at [fraction] of the running transition. */
    fun setTarget(target: Array<FloatArray>, fraction: Float, baseline: Float) {
        val shown = if (to.isEmpty()) null else values(fraction).map { it.copyOf() }
        from = Array(target.size) { series ->
            val old = shown?.getOrNull(series)
            FloatArray(target[series].size) { index ->
                val previous = if (old != null && index < old.size) old[index] else Float.NaN
                if (previous.isNaN()) baseline else previous
            }
        }
        to = target
        current = Array(target.size) { FloatArray(target[it].size) }
    }

    fun clear() {
        from = emptyArray()
        to = emptyArray()
        current = emptyArray()
    }

    /** The values at [fraction] (0 = start, 1 = target), written into a reused buffer. */
    fun values(fraction: Float): Array<FloatArray> {
        for (series in to.indices) {
            val start = from[series]
            val end = to[series]
            val out = current[series]
            for (index in end.indices) {
                val target = end[index]
                out[index] = if (target.isNaN()) Float.NaN else start[index] + (target - start[index]) * fraction
            }
        }
        return current
    }
}
