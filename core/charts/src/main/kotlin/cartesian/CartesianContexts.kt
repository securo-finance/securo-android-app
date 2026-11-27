package com.usesecuro.core.charts.cartesian

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianChartRanges
import com.usesecuro.core.charts.common.data.ExtraStore
import kotlin.math.floor
import kotlin.math.roundToInt

/** What formatters can read while the chart measures. Mirrors Vico's `CartesianMeasuringContext`. */
interface CartesianMeasuringContext {
    val model: CartesianChartModel
    val ranges: CartesianChartRanges
    val extraStore: ExtraStore get() = model.extraStore
}

/**
 * Geometry of the current frame. One instance per host, updated in place each frame, so drawing
 * allocates nothing. Mirrors Vico's `CartesianDrawingContext`.
 */
class CartesianDrawingContext internal constructor() : CartesianMeasuringContext {
    lateinit var scope: DrawScope
        internal set
    override lateinit var model: CartesianChartModel
        internal set
    override lateinit var ranges: CartesianChartRanges
        internal set

    /** Where the data is drawn (inside the axes). */
    var layerBounds: Rect = Rect.Zero
        internal set

    /** Columns occupy a slot around each x; lines alone run edge to edge. */
    var usesSegments: Boolean = false
        internal set

    /**
     * Right-to-left layouts mirror the x axis: the first x sits at the right edge, so time runs
     * in reading order. Set from the draw scope's layout direction each frame.
     */
    var isRtl: Boolean = false
        internal set

    /** Where y = 0 sits, as a fraction of the layer height (clamped to the layer). */
    var baseline: Float = 0f
        internal set

    val xCount: Int get() = model.xCount

    /** Distance between neighboring x positions. */
    val xSpacing: Float
        get() = when {
            usesSegments -> layerBounds.width / xCount.coerceAtLeast(1)
            xCount > 1 -> layerBounds.width / (xCount - 1)
            else -> layerBounds.width
        }

    fun xAt(index: Int): Float {
        val offset = when {
            usesSegments -> (index + SLOT_CENTER) * xSpacing
            xCount > 1 -> index * xSpacing
            else -> return layerBounds.center.x
        }
        return if (isRtl) layerBounds.right - offset else layerBounds.left + offset
    }

    /** Canvas y of a value normalized to the y range (0 = bottom, 1 = top). */
    fun yAt(normalized: Float): Float = layerBounds.bottom - normalized * layerBounds.height

    val baselineY: Float get() = yAt(baseline)

    /** The x index under a pointer at canvas [x]. */
    internal fun indexAt(x: Float): Int {
        if (xCount == 0) return -1
        val relative = (if (isRtl) layerBounds.right - x else x - layerBounds.left) / xSpacing
        val index = if (usesSegments) floor(relative).toInt() else relative.roundToInt()
        return index.coerceIn(0, xCount - 1)
    }
}

/** Columns sit in the middle of their slot. */
private const val SLOT_CENTER = 0.5f
