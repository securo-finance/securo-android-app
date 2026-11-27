package com.usesecuro.core.charts.cartesian

/*
 * The cartesian chart engine of :core:charts, modeled on Vico
 * (https://github.com/patrykandpatrick/vico, Apache License 2.0): same concepts and names
 * (model producer, layers, axes, marker, extras, host), written for this app with a smaller
 * surface. See NOTICE in this module.
 */

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.usesecuro.core.charts.cartesian.axis.AxisLabelGap
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianChartRanges
import com.usesecuro.core.charts.cartesian.data.CartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.niceScale
import com.usesecuro.core.charts.cartesian.layer.CartesianLayer
import com.usesecuro.core.charts.cartesian.marker.CartesianMarker
import com.usesecuro.core.charts.cartesian.marker.CartesianMarkerController
import com.usesecuro.core.charts.common.ValueTransition
import com.usesecuro.core.charts.common.component.HorizontalPosition
import com.usesecuro.core.charts.common.component.VerticalPosition
import kotlin.math.ceil

/** Layers on shared axes, with an optional marker. Mirrors Vico's `CartesianChart`. */
class CartesianChart internal constructor(
    internal val layers: List<CartesianLayer>,
    internal val startAxis: VerticalAxis?,
    internal val bottomAxis: HorizontalAxis?,
    internal val marker: CartesianMarker?,
    internal val markerController: CartesianMarkerController,
) {
    internal val usesSegments = layers.any { it.usesSegments }
}

@Composable
fun rememberCartesianChart(
    vararg layers: CartesianLayer,
    startAxis: VerticalAxis? = null,
    bottomAxis: HorizontalAxis? = null,
    marker: CartesianMarker? = null,
    markerController: CartesianMarkerController = CartesianMarkerController.ShowOnPress,
): CartesianChart {
    val layerList = layers.toList()
    return remember(layerList, startAxis, bottomAxis, marker, markerController) {
        CartesianChart(layerList, startAxis, bottomAxis, marker, markerController)
    }
}

/**
 * Per-host state. Everything that depends only on the model (ranges, normalized targets) is
 * computed once in [setModel]; everything that depends on the size (bounds, label layouts) once
 * per size in [measureIfNeeded]. A frame then only interpolates and draws.
 */
internal class CartesianChartState(val chart: CartesianChart) {
    var model: CartesianChartModel? = null
        private set
    private val layerModels = arrayOfNulls<CartesianLayerModel>(chart.layers.size)
    private val transitions = Array(chart.layers.size) { ValueTransition() }
    private val frameValues = arrayOfNulls<Array<FloatArray>>(chart.layers.size)
    private var yTicks = DoubleArray(0)
    private lateinit var ranges: CartesianChartRanges
    private var baseline = 0f

    /** Bumped on every model change; read while drawing so the canvas redraws. */
    val version = mutableIntStateOf(0)

    /** Pointer x of the marker, `NaN` when hidden. Read only while drawing: moving it never recomposes. */
    val markerX = mutableFloatStateOf(Float.NaN)

    val context = CartesianDrawingContext()

    private var measuredSize = Size.Zero
    private var measuredVersion = -1
    private var measuredDensity = 0f
    private var measuredRtl = false
    private var yLabels: Array<TextLayoutResult?> = emptyArray()
    private var xLabels: Array<TextLayoutResult?> = emptyArray()
    private var xLabelSpacing = 1
    private var layerBounds = Rect.Zero

    /**
     * Where start-aligned y labels begin: the widest label's far edge (its left edge, or its right
     * edge in right-to-left layouts, where the axis sits on the right).
     */
    private var yLabelStart = 0f

    fun setModel(model: CartesianChartModel, fraction: Float) {
        // Pair each layer with the first unused model it accepts, like Vico.
        val used = BooleanArray(model.models.size)
        chart.layers.forEachIndexed { i, layer ->
            val index = model.models.indices.firstOrNull { !used[it] && layer.accepts(model.models[it]) }
            if (index != null) used[index] = true
            layerModels[i] = index?.let { model.models[it] }
        }

        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        chart.layers.forEachIndexed { i, layer ->
            val layerModel = layerModels[i] ?: return@forEachIndexed
            val data = layer.dataYRange(layerModel) ?: (0.0..0.0)
            minY = minOf(minY, layer.rangeProvider.getMinY(data.start, data.endInclusive, model.extraStore))
            maxY = maxOf(maxY, layer.rangeProvider.getMaxY(data.start, data.endInclusive, model.extraStore))
        }
        val scale = niceScale(minY, maxY, chart.startAxis?.itemPlacer?.count ?: DEFAULT_TICKS)
        yTicks = scale.ticks
        ranges = CartesianChartRanges(0.0, (model.xCount - 1).coerceAtLeast(0).toDouble(), scale.min, scale.max)
        baseline = ((0.0 - scale.min) / (scale.max - scale.min)).coerceIn(0.0, 1.0).toFloat()

        chart.layers.forEachIndexed { i, layer ->
            val layerModel = layerModels[i]
            if (layerModel == null) transitions[i].clear() else transitions[i].setTarget(layer.drawingValues(layerModel, ranges, baseline), fraction, baseline)
        }
        this.model = model
        version.intValue++
    }

    fun draw(scope: DrawScope, fraction: Float, measurer: TextMeasurer) {
        // Reading the version subscribes this draw to model changes.
        version.intValue
        val model = model ?: return
        if (model.xCount == 0) return
        val context = context.also {
            it.scope = scope
            it.model = model
            it.ranges = ranges
            it.usesSegments = chart.usesSegments
            it.baseline = baseline
            it.isRtl = scope.layoutDirection == LayoutDirection.Rtl
        }
        measureIfNeeded(scope, measurer)
        context.layerBounds = layerBounds
        if (layerBounds.width <= 0f || layerBounds.height <= 0f) return

        for (i in chart.layers.indices) frameValues[i] = if (layerModels[i] == null) null else transitions[i].values(fraction)

        drawYGuidelines(context)
        val target = markerTarget(context)
        if (target != null) chart.marker?.drawUnderLayers(context, target)

        // A little room so strokes on the top and bottom gridlines are not cut in half.
        val bleed = with(scope) { 4.dp.toPx() }
        scope.clipRect(left = layerBounds.left - bleed, top = layerBounds.top - bleed, right = layerBounds.right + bleed, bottom = layerBounds.bottom + bleed) {
            chart.layers.forEachIndexed { i, layer ->
                val values = frameValues[i] ?: return@forEachIndexed
                layer.draw(context, layerModels[i]!!, values)
            }
        }

        drawAxes(context)
        if (target != null) chart.marker?.drawOverLayers(context, target, measurer)
    }

    private fun markerTarget(context: CartesianDrawingContext): CartesianMarker.Target? {
        val x = markerX.floatValue
        if (chart.marker == null || x.isNaN()) return null
        val index = context.indexAt(x)
        if (index < 0) return null
        val entries = ArrayList<CartesianMarker.Target.Entry>(EXPECTED_MARKER_ENTRIES)
        chart.layers.forEachIndexed { i, layer ->
            val values = frameValues[i] ?: return@forEachIndexed
            layer.addMarkerEntries(context, layerModels[i]!!, values, index, entries)
        }
        return if (entries.isEmpty()) null else CartesianMarker.Target(index, context.xAt(index), entries)
    }

    private fun measureIfNeeded(scope: DrawScope, measurer: TextMeasurer) {
        val rtl = context.isRtl
        if (scope.size == measuredSize && version.intValue == measuredVersion && scope.density == measuredDensity && rtl == measuredRtl) return
        measuredSize = scope.size
        measuredVersion = version.intValue
        measuredDensity = scope.density
        measuredRtl = rtl
        val context = context
        val gap = with(scope) { AxisLabelGap.toPx() }
        val edge = with(scope) { 4.dp.toPx() }

        val startAxis = chart.startAxis
        yLabels = startAxis?.label?.let { label -> Array(yTicks.size) { label.measure(measurer, startAxis.valueFormatter.format(context, yTicks[it])) } } ?: emptyArray()
        val startLabelWidth = startAxis?.label?.let { label -> yLabels.maxOfOrNull { label.width(scope, it!!) } } ?: 0f
        val yLabelHalfHeight = startAxis?.label?.let { label -> yLabels.maxOfOrNull { label.height(scope, it!!) / 2 } } ?: 0f

        val bottomAxis = chart.bottomAxis
        val xCount = context.xCount
        xLabels = bottomAxis?.label?.let { label -> Array(xCount) { label.measure(measurer, bottomAxis.valueFormatter.format(context, it.toDouble())) } } ?: emptyArray()
        val xLabelWidths = bottomAxis?.label?.let { label -> xLabels.map { label.width(scope, it!!) } } ?: emptyList()
        val bottomHeight = bottomAxis?.label?.let { label -> xLabels.maxOfOrNull { label.height(scope, it!!) }?.plus(gap) } ?: 0f

        val markerMargin = chart.marker?.topMargin(context, measurer) ?: 0f
        val top = maxOf(markerMargin, yLabelHalfHeight, edge)
        // The vertical axis sits on the start side: the right one in right-to-left layouts.
        val axisRoom = if (startAxis?.label != null) startLabelWidth + gap else edge
        val bounds = horizontalLayerBounds(scope.size.width, axisRoom, edge, rtl, xLabelWidths.takeUnless { chart.usesSegments })
        layerBounds = Rect(bounds.first, top, bounds.second, scope.size.height - bottomHeight)
        yLabelStart = if (rtl) bounds.second + gap + startLabelWidth else bounds.first - gap - startLabelWidth
        context.layerBounds = layerBounds

        xLabelSpacing = bottomAxis?.itemPlacer?.spacing ?: run {
            val widest = xLabelWidths.maxOrNull() ?: 0f
            ceil((widest + gap * 2) / context.xSpacing.coerceAtLeast(1f)).toInt().coerceAtLeast(1)
        }
    }

    private fun drawYGuidelines(context: CartesianDrawingContext) {
        val guideline = chart.startAxis?.guideline ?: return
        for (tick in yTicks) {
            val y = context.yAt(((tick - ranges.minY) / ranges.yLength).toFloat())
            guideline.drawHorizontal(context.scope, layerBounds.left, layerBounds.right, y)
        }
    }

    private fun drawAxes(context: CartesianDrawingContext) {
        val scope = context.scope
        val gap = with(scope) { AxisLabelGap.toPx() }
        chart.startAxis?.let { axis ->
            val rtl = context.isRtl
            val axisX = if (rtl) layerBounds.right else layerBounds.left
            axis.line?.drawVertical(scope, axisX, layerBounds.top, layerBounds.bottom)
            val label = axis.label ?: return@let
            // Physical sides: away from the layer is the left in LTR and the right in RTL.
            val awayFromLayer = if (rtl) HorizontalPosition.End else HorizontalPosition.Start
            val towardLayer = if (rtl) HorizontalPosition.Start else HorizontalPosition.End
            val nearX = if (rtl) axisX + gap else axisX - gap
            yTicks.forEachIndexed { i, tick ->
                val y = context.yAt(((tick - ranges.minY) / ranges.yLength).toFloat())
                when (axis.labelAlignment) {
                    VerticalAxis.LabelAlignment.Start -> label.draw(scope, yLabels[i]!!, yLabelStart, y, towardLayer, VerticalPosition.Center)
                    VerticalAxis.LabelAlignment.End -> label.draw(scope, yLabels[i]!!, nearX, y, awayFromLayer, VerticalPosition.Center)
                }
            }
        }
        chart.bottomAxis?.let { axis ->
            axis.line?.drawHorizontal(scope, layerBounds.left, layerBounds.right, layerBounds.bottom)
            val offset = axis.itemPlacer.offset
            for (i in 0 until context.xCount) {
                if (i < offset || (i - offset) % xLabelSpacing != 0) continue
                val x = context.xAt(i)
                axis.guideline?.drawVertical(scope, x, layerBounds.top, layerBounds.bottom)
                val layout = xLabels.getOrNull(i) ?: continue
                axis.label?.draw(scope, layout, x, layerBounds.bottom + gap, HorizontalPosition.Center, VerticalPosition.Bottom)
            }
        }
    }

    private companion object {
        const val DEFAULT_TICKS = 5
    }
}

/**
 * The layer's left and right edges in a chart [width] wide: [axisRoom] on the start side (the
 * left, or the right when [rtl]), [edge] on the other. With [xLabelWidths] (edge-to-edge lines,
 * whose first and last labels sit on the bounds), each end keeps half its label on screen; the
 * first x is on the left in LTR and on the right in RTL.
 */
internal fun horizontalLayerBounds(width: Float, axisRoom: Float, edge: Float, rtl: Boolean, xLabelWidths: List<Float>?): Pair<Float, Float> {
    var left = if (rtl) edge else axisRoom
    var right = width - if (rtl) axisRoom else edge
    if (!xLabelWidths.isNullOrEmpty()) {
        val leftLabel = if (rtl) xLabelWidths.last() else xLabelWidths.first()
        val rightLabel = if (rtl) xLabelWidths.first() else xLabelWidths.last()
        left = maxOf(left, leftLabel / 2)
        right = minOf(right, width - rightLabel / 2)
    }
    return left to right
}

/** Initial capacity for the entries under a marker: a few series at most. */
private const val EXPECTED_MARKER_ENTRIES = 4
