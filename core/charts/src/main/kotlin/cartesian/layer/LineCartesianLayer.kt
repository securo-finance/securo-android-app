package com.usesecuro.core.charts.cartesian.layer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usesecuro.core.charts.cartesian.CartesianDrawingContext
import com.usesecuro.core.charts.cartesian.data.CartesianChartRanges
import com.usesecuro.core.charts.cartesian.data.CartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.marker.CartesianMarker
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.Component
import com.usesecuro.core.charts.common.currentChartTheme
import com.usesecuro.core.charts.common.data.ExtraStore
import kotlin.math.abs
import kotlin.math.min

/**
 * Series drawn as lines, optionally smoothed, with an area fill under them. Mirrors Vico's
 * `LineCartesianLayer`. The two paths are reused across frames ([Path.rewind]).
 */
class LineCartesianLayer internal constructor(
    val lineProvider: LineProvider,
    override val rangeProvider: CartesianLayerRangeProvider,
) : CartesianLayer() {

    private val linePath = Path()
    private val areaPath = Path()

    override fun accepts(model: CartesianLayerModel) = model is LineCartesianLayerModel

    override fun dataYRange(model: CartesianLayerModel) = model.series.finiteRange()

    override fun drawingValues(model: CartesianLayerModel, ranges: CartesianChartRanges, baseline: Float) =
        Array(model.series.size) { series -> model.series[series].let { y -> FloatArray(y.size) { ranges.normalize(y[it]) } } }

    override fun draw(context: CartesianDrawingContext, model: CartesianLayerModel, values: Array<FloatArray>) {
        val scope = context.scope
        val bounds = context.layerBounds
        val baseY = context.baselineY
        for (series in values.indices) {
            val line = lineProvider.getLine(series, context.extraStore)
            val ys = values[series]
            buildPaths(context, line.interpolator, ys, baseY)
            line.areaFill?.let { area ->
                area.split(scope, bounds.top, baseY) { fill, top, bottom ->
                    val brush = fill.brush(top, bottom)
                    if (brush == null) scope.drawPath(areaPath, fill.color) else scope.drawPath(areaPath, brush)
                }
            }
            val stroke = line.strokeStyle(scope)
            line.fill.split(scope, baseY) { fill, _, _ ->
                val brush = fill.brush(bounds.top, bounds.bottom)
                if (brush == null) scope.drawPath(linePath, fill.color, style = stroke) else scope.drawPath(linePath, brush, style = stroke)
            }
            drawLonePoints(context, line, ys, stroke.width)
            line.pointProvider?.let { provider -> drawPoints(context, provider, ys) }
        }
    }

    /** Line and area paths for one series; a `NaN` starts a new segment. */
    private fun buildPaths(context: CartesianDrawingContext, interpolator: Interpolator, ys: FloatArray, baseY: Float) {
        linePath.rewind()
        areaPath.rewind()
        val height = context.layerBounds.height
        var started = false
        var segmentStartX = 0f
        var previousX = 0f
        var previousY = 0f
        for (index in ys.indices) {
            val value = ys[index]
            if (value.isNaN()) {
                if (started) closeArea(previousX, segmentStartX, baseY)
                started = false
                continue
            }
            val x = context.xAt(index)
            val y = context.yAt(value)
            if (!started) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, baseY)
                areaPath.lineTo(x, y)
                segmentStartX = x
                started = true
            } else {
                interpolator.connect(linePath, previousX, previousY, x, y, height)
                interpolator.connect(areaPath, previousX, previousY, x, y, height)
            }
            previousX = x
            previousY = y
        }
        if (started) closeArea(previousX, segmentStartX, baseY)
    }

    private fun closeArea(endX: Float, startX: Float, baseY: Float) {
        areaPath.lineTo(endX, baseY)
        areaPath.lineTo(startX, baseY)
        areaPath.close()
    }

    /** A value with gaps on both sides has no segment to draw: show it as a dot. */
    private fun drawLonePoints(context: CartesianDrawingContext, line: Line, ys: FloatArray, strokeWidth: Float) {
        for (index in ys.indices) {
            if (ys[index].isNaN()) continue
            val before = index == 0 || ys[index - 1].isNaN()
            val after = index == ys.lastIndex || ys[index + 1].isNaN()
            if (before && after) {
                val color = line.fill.colorFor(ys[index] >= context.baseline)
                context.scope.drawCircle(color, strokeWidth * POINT_RADIUS_RATIO, androidx.compose.ui.geometry.Offset(context.xAt(index), context.yAt(ys[index])))
            }
        }
    }

    private fun drawPoints(context: CartesianDrawingContext, provider: PointProvider, ys: FloatArray) {
        for (index in ys.indices) {
            if (ys[index].isNaN()) continue
            val point = provider.getPoint(index, context.extraStore) ?: continue
            val half = with(context.scope) { point.size.toPx() } / 2
            val x = context.xAt(index)
            val y = context.yAt(ys[index])
            point.component.draw(context.scope, x - half, y - half, x + half, y + half)
        }
    }

    override fun addMarkerEntries(
        context: CartesianDrawingContext,
        model: CartesianLayerModel,
        values: Array<FloatArray>,
        index: Int,
        out: MutableList<CartesianMarker.Target.Entry>,
    ) {
        for (series in values.indices) {
            val raw = model.series[series].getOrNull(index) ?: continue
            if (raw.isNaN()) continue
            val shown = values[series][index]
            val line = lineProvider.getLine(series, context.extraStore)
            out += CartesianMarker.Target.Entry(
                seriesIndex = series,
                value = raw.toDouble(),
                color = line.fill.colorFor(raw >= 0f),
                canvasY = context.yAt(shown),
                showsIndicator = true,
            )
        }
    }

    /** How one series looks. Mirrors Vico's `LineCartesianLayer.Line`. */
    class Line(
        val fill: LineFill,
        val stroke: LineStroke = LineStroke.Continuous(),
        val areaFill: AreaFill? = null,
        val pointProvider: PointProvider? = null,
        val interpolator: Interpolator = Interpolator.Sharp,
    ) {
        private var cachedStroke: Stroke? = null
        private var cachedDensity = 0f

        internal fun strokeStyle(density: Density): Stroke {
            cachedStroke?.let { if (cachedDensity == density.density) return it }
            val width = with(density) { stroke.thickness.toPx() }
            val effect = (stroke as? LineStroke.Dashed)?.let {
                with(density) { PathEffect.dashPathEffect(floatArrayOf(it.dashLength.toPx(), it.gapLength.toPx())) }
            }
            return Stroke(width = width, cap = stroke.cap, join = StrokeJoin.Round, pathEffect = effect).also {
                cachedStroke = it
                cachedDensity = density.density
            }
        }
    }

    /** Line color: one fill, or one above and one below zero. */
    sealed class LineFill {
        internal abstract fun colorFor(positive: Boolean): Color

        internal abstract fun split(scope: DrawScope, baseY: Float, draw: (Fill, top: Float, bottom: Float) -> Unit)

        private class Single(val fill: Fill) : LineFill() {
            override fun colorFor(positive: Boolean) = fill.representativeColor

            override fun split(scope: DrawScope, baseY: Float, draw: (Fill, Float, Float) -> Unit) = draw(fill, 0f, scope.size.height)
        }

        private class Split(val topFill: Fill, val bottomFill: Fill) : LineFill() {
            override fun colorFor(positive: Boolean) = (if (positive) topFill else bottomFill).representativeColor

            override fun split(scope: DrawScope, baseY: Float, draw: (Fill, Float, Float) -> Unit) {
                scope.clipRect(bottom = baseY) { draw(topFill, 0f, baseY) }
                scope.clipRect(top = baseY) { draw(bottomFill, baseY, size.height) }
            }
        }

        companion object {
            fun single(fill: Fill): LineFill = Single(fill)

            /** E.g. green above zero and red below, for a balance that can go negative. */
            fun double(topFill: Fill, bottomFill: Fill): LineFill = Split(topFill, bottomFill)
        }
    }

    /** The area between the line and zero. Gradients stretch from the line's side to the zero line. */
    sealed class AreaFill {
        internal abstract fun split(scope: DrawScope, top: Float, baseY: Float, draw: (Fill, top: Float, bottom: Float) -> Unit)

        private class Single(val fill: Fill) : AreaFill() {
            override fun split(scope: DrawScope, top: Float, baseY: Float, draw: (Fill, Float, Float) -> Unit) {
                scope.clipRect(bottom = baseY) { draw(fill, top, baseY) }
                // Below zero the gradient runs the other way, still fading towards the zero line.
                scope.clipRect(top = baseY) { draw(fill, size.height, baseY) }
            }
        }

        private class Split(val topFill: Fill, val bottomFill: Fill) : AreaFill() {
            override fun split(scope: DrawScope, top: Float, baseY: Float, draw: (Fill, Float, Float) -> Unit) {
                scope.clipRect(bottom = baseY) { draw(topFill, top, baseY) }
                scope.clipRect(top = baseY) { draw(bottomFill, size.height, baseY) }
            }
        }

        companion object {
            fun single(fill: Fill): AreaFill = Single(fill)

            fun double(topFill: Fill, bottomFill: Fill): AreaFill = Split(topFill, bottomFill)
        }
    }

    sealed class LineStroke(val thickness: Dp, val cap: StrokeCap) {
        class Continuous(thickness: Dp = 2.dp, cap: StrokeCap = StrokeCap.Round) : LineStroke(thickness, cap)

        class Dashed(
            thickness: Dp = 2.dp,
            cap: StrokeCap = StrokeCap.Round,
            val dashLength: Dp = 4.dp,
            val gapLength: Dp = 4.dp,
        ) : LineStroke(thickness, cap)
    }

    /** How consecutive points are joined. Mirrors Vico's `LineCartesianLayer.Interpolator`. */
    abstract class Interpolator internal constructor() {
        internal abstract fun connect(path: Path, x0: Float, y0: Float, x1: Float, y1: Float, height: Float)

        companion object {
            val Sharp: Interpolator = object : Interpolator() {
                override fun connect(path: Path, x0: Float, y0: Float, x1: Float, y1: Float, height: Float) = path.lineTo(x1, y1)
            }

            /**
             * Smooth curves that never overshoot the points (the control points keep each point's y),
             * with Vico's curvature rule: flatter where the step is small.
             */
            fun cubic(curvature: Float = 0.5f): Interpolator = Cubic(curvature)
        }

        private class Cubic(private val curvature: Float) : Interpolator() {
            override fun connect(path: Path, x0: Float, y0: Float, x1: Float, y1: Float, height: Float) {
                val offset = min(1f, if (height > 0f) CURVE_STEEPNESS * abs(y1 - y0) / height else 1f) * curvature * (x1 - x0)
                path.cubicTo(x0 + offset, y0, x1 - offset, y1, x1, y1)
            }
        }
    }

    class Point(val component: Component, val size: Dp = 8.dp)

    fun interface PointProvider {
        fun getPoint(index: Int, extraStore: ExtraStore): Point?

        companion object {
            fun single(point: Point): PointProvider = PointProvider { _, _ -> point }
        }
    }

    /** Picks the [Line] of each series. Mirrors Vico's `LineCartesianLayer.LineProvider`. */
    fun interface LineProvider {
        fun getLine(seriesIndex: Int, extraStore: ExtraStore): Line

        companion object {
            /** Series i uses `lines[i % lines.size]`. */
            fun series(vararg lines: Line): LineProvider = series(lines.toList())

            fun series(lines: List<Line>): LineProvider {
                require(lines.isNotEmpty()) { "At least one line is needed" }
                return LineProvider { index, _ -> lines[index % lines.size] }
            }
        }
    }

    companion object
}

@Composable
fun LineCartesianLayer.Companion.rememberLine(
    fill: LineCartesianLayer.LineFill,
    stroke: LineCartesianLayer.LineStroke = LineCartesianLayer.LineStroke.Continuous(),
    areaFill: LineCartesianLayer.AreaFill? = null,
    pointProvider: LineCartesianLayer.PointProvider? = null,
    interpolator: LineCartesianLayer.Interpolator = LineCartesianLayer.Interpolator.Sharp,
): LineCartesianLayer.Line = remember(fill, stroke, areaFill, pointProvider, interpolator) {
    LineCartesianLayer.Line(fill, stroke, areaFill, pointProvider, interpolator)
}

/** Default lines: theme colors, smoothed, with a fading area. */
@Composable
fun rememberLineCartesianLayer(
    lineProvider: LineCartesianLayer.LineProvider = defaultLineProvider(),
    rangeProvider: CartesianLayerRangeProvider = CartesianLayerRangeProvider.auto(),
): LineCartesianLayer = remember(lineProvider, rangeProvider) { LineCartesianLayer(lineProvider, rangeProvider) }

@Composable
private fun defaultLineProvider(): LineCartesianLayer.LineProvider {
    val colors = currentChartTheme().lineCartesianLayerColors
    return remember(colors) {
        LineCartesianLayer.LineProvider.series(
            colors.map { color ->
                LineCartesianLayer.Line(
                    fill = LineCartesianLayer.LineFill.single(Fill(color)),
                    areaFill = LineCartesianLayer.AreaFill.single(Fill.verticalGradient(color.copy(alpha = 0.3f), color.copy(alpha = 0f))),
                    interpolator = LineCartesianLayer.Interpolator.cubic(),
                )
            },
        )
    }
}

/** A lone point's dot, relative to the line's width. */
private const val POINT_RADIUS_RATIO = 1.5f

/** Curves soften toward flat segments: a rise of a quarter of the height gets the full curvature. */
private const val CURVE_STEEPNESS = 4
