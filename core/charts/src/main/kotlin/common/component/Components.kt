package com.usesecuro.core.charts.common.component

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.Insets
import com.usesecuro.core.charts.common.currentChartTheme

/** Something drawable inside a box, such as a marker indicator. Mirrors Vico's `Component`. */
interface Component {
    fun draw(scope: DrawScope, left: Float, top: Float, right: Float, bottom: Float)
}

/**
 * A [Shape] painted with a [Fill] and an optional outline. Circles and rectangles are drawn
 * directly (no outline objects); other shapes go through [Shape.createOutline].
 */
open class ShapeComponent(
    val fill: Fill,
    val shape: Shape = RectangleShape,
    val strokeFill: Fill = Fill.Transparent,
    val strokeThickness: Dp = 0.dp,
) : Component {

    override fun draw(scope: DrawScope, left: Float, top: Float, right: Float, bottom: Float) {
        val width = right - left
        val height = bottom - top
        if (width <= 0f || height <= 0f) return
        paintShape(scope, left, top, width, height, fill, style = null)
        if (strokeThickness > 0.dp && strokeFill != Fill.Transparent) {
            val stroke = with(scope) { strokeThickness.toPx() }
            // Keep the outline inside the box.
            val inset = stroke / 2
            paintShape(scope, left + inset, top + inset, width - stroke, height - stroke, strokeFill, Stroke(stroke))
        }
    }

    private fun paintShape(scope: DrawScope, left: Float, top: Float, width: Float, height: Float, fill: Fill, style: Stroke?) {
        if (width <= 0f || height <= 0f) return
        val brush = fill.brush(top, top + height)
        with(scope) {
            when {
                shape === CircleShape -> {
                    val center = Offset(left + width / 2, top + height / 2)
                    val radius = minOf(width, height) / 2
                    val drawStyle = style ?: androidx.compose.ui.graphics.drawscope.Fill
                    if (brush == null) drawCircle(fill.color, radius, center, style = drawStyle) else drawCircle(brush, radius, center, style = drawStyle)
                }
                shape === RectangleShape -> {
                    val drawStyle = style ?: androidx.compose.ui.graphics.drawscope.Fill
                    if (brush == null) {
                        drawRect(fill.color, Offset(left, top), Size(width, height), style = drawStyle)
                    } else {
                        drawRect(brush, Offset(left, top), Size(width, height), style = drawStyle)
                    }
                }
                else -> {
                    val outline = shape.createOutline(Size(width, height), layoutDirection, this)
                    val drawStyle = style ?: androidx.compose.ui.graphics.drawscope.Fill
                    translate(left, top) {
                        if (brush == null) drawOutline(outline, fill.color, style = drawStyle) else drawOutline(outline, brush, style = drawStyle)
                    }
                }
            }
        }
    }
}

/**
 * A straight line (axis, guideline) or a bar (a column): a [ShapeComponent] stretched along one
 * direction with a [thickness]. Dashed when [dashLength] is set. Mirrors Vico's `LineComponent`.
 */
open class LineComponent(
    fill: Fill,
    val thickness: Dp = 1.dp,
    shape: Shape = RectangleShape,
    val dashLength: Dp = 0.dp,
    val gapLength: Dp = 0.dp,
) : ShapeComponent(fill, shape) {

    private var dashEffect: PathEffect? = null
    private var dashDensity = 0f

    fun drawVertical(scope: DrawScope, x: Float, top: Float, bottom: Float, thickness: Float = with(scope) { this@LineComponent.thickness.toPx() }) {
        val y0 = minOf(top, bottom)
        val y1 = maxOf(top, bottom)
        if (dashLength > 0.dp) {
            drawDashed(scope, Offset(x, y0), Offset(x, y1), thickness)
        } else {
            draw(scope, x - thickness / 2, y0, x + thickness / 2, y1)
        }
    }

    fun drawHorizontal(scope: DrawScope, left: Float, right: Float, y: Float, thickness: Float = with(scope) { this@LineComponent.thickness.toPx() }) {
        if (dashLength > 0.dp) {
            drawDashed(scope, Offset(left, y), Offset(right, y), thickness)
        } else {
            draw(scope, left, y - thickness / 2, right, y + thickness / 2)
        }
    }

    private fun drawDashed(scope: DrawScope, start: Offset, end: Offset, thickness: Float) {
        if (dashEffect == null || dashDensity != scope.density) {
            dashDensity = scope.density
            dashEffect = with(scope) { PathEffect.dashPathEffect(floatArrayOf(dashLength.toPx(), gapLength.toPx())) }
        }
        val brush: Brush? = fill.brush(start.y, end.y)
        if (brush == null) {
            scope.drawLine(fill.color, start, end, thickness, pathEffect = dashEffect)
        } else {
            scope.drawLine(brush, start, end, thickness, pathEffect = dashEffect)
        }
    }
}

/** Where a text box sits relative to its anchor point. */
enum class HorizontalPosition { Start, Center, End }

enum class VerticalPosition { Top, Center, Bottom }

/**
 * Text with padding and an optional [background] bubble. Measuring goes through a [TextMeasurer],
 * whose cache makes re-measuring the same label free. Mirrors Vico's `TextComponent`.
 */
class TextComponent(
    val style: TextStyle,
    val padding: Insets = Insets.Zero,
    val background: ShapeComponent? = null,
    val lineCount: Int = 1,
) {
    fun measure(measurer: TextMeasurer, text: CharSequence, maxWidth: Int = Constraints.Infinity): TextLayoutResult =
        measurer.measure(
            text = if (text is AnnotatedString) text else AnnotatedString(text.toString()),
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = lineCount,
            constraints = Constraints(maxWidth = maxWidth.coerceAtLeast(0)),
        )

    /** Width of the whole box (text plus padding). */
    fun width(scope: DrawScope, layout: TextLayoutResult): Float =
        layout.size.width + with(scope) { (padding.start + padding.end).toPx() }

    fun height(scope: DrawScope, layout: TextLayoutResult): Float =
        layout.size.height + with(scope) { (padding.top + padding.bottom).toPx() }

    /**
     * Draws the box anchored at ([x], [y]): [horizontal] `Start` puts the box before [x], `End` after
     * it; [vertical] `Top` puts it above [y], `Bottom` below.
     */
    fun draw(
        scope: DrawScope,
        layout: TextLayoutResult,
        x: Float,
        y: Float,
        horizontal: HorizontalPosition = HorizontalPosition.Center,
        vertical: VerticalPosition = VerticalPosition.Center,
    ) {
        val width = width(scope, layout)
        val height = height(scope, layout)
        val left = when (horizontal) {
            HorizontalPosition.Start -> x - width
            HorizontalPosition.Center -> x - width / 2
            HorizontalPosition.End -> x
        }
        val top = when (vertical) {
            VerticalPosition.Top -> y - height
            VerticalPosition.Center -> y - height / 2
            VerticalPosition.Bottom -> y
        }
        background?.draw(scope, left, top, left + width, top + height)
        with(scope) {
            drawText(layout, topLeft = Offset(left + padding.start.toPx(), top + padding.top.toPx()))
        }
    }
}

@Composable
fun rememberShapeComponent(
    fill: Fill,
    shape: Shape = RectangleShape,
    strokeFill: Fill = Fill.Transparent,
    strokeThickness: Dp = 0.dp,
): ShapeComponent = remember(fill, shape, strokeFill, strokeThickness) { ShapeComponent(fill, shape, strokeFill, strokeThickness) }

@Composable
fun rememberLineComponent(
    fill: Fill = Fill(currentChartTheme().lineColor),
    thickness: Dp = 1.dp,
    shape: Shape = RectangleShape,
    dashLength: Dp = 0.dp,
    gapLength: Dp = 0.dp,
): LineComponent = remember(fill, thickness, shape, dashLength, gapLength) { LineComponent(fill, thickness, shape, dashLength, gapLength) }

@Composable
fun rememberTextComponent(
    style: TextStyle = TextStyle(color = currentChartTheme().textColor, fontSize = 12.sp),
    padding: Insets = Insets.Zero,
    background: ShapeComponent? = null,
    lineCount: Int = 1,
): TextComponent = remember(style, padding, background, lineCount) { TextComponent(style, padding, background, lineCount) }

/** Small muted labels, as on Vico's axes. */
@Composable
fun rememberAxisLabelComponent(
    style: TextStyle = TextStyle(color = currentChartTheme().textColor, fontSize = 11.sp),
    padding: Insets = Insets.symmetric(horizontal = 4.dp, vertical = 2.dp),
): TextComponent = rememberTextComponent(style, padding)

/** Thin dashed lines behind the data. */
@Composable
fun rememberAxisGuidelineComponent(
    fill: Fill = Fill(currentChartTheme().guidelineColor),
    thickness: Dp = 1.dp,
    dashLength: Dp = 4.dp,
    gapLength: Dp = 4.dp,
): LineComponent = rememberLineComponent(fill, thickness, RectangleShape, dashLength, gapLength)

@Composable
fun rememberAxisLineComponent(
    fill: Fill = Fill(currentChartTheme().lineColor),
    thickness: Dp = 1.dp,
): LineComponent = rememberLineComponent(fill, thickness)

/** A colored dot with a ring in the surface color: stands out over lines and areas. */
@Composable
fun rememberIndicatorComponent(): (Color) -> Component {
    val ring = Fill(currentChartTheme().surfaceColor)
    return remember(ring) {
        // One component per color, reused on every frame.
        val cache = HashMap<Color, Component>()
        val indicator: (Color) -> Component = { color -> cache.getOrPut(color) { ShapeComponent(Fill(color), CircleShape, ring, 2.5.dp) } }
        indicator
    }
}
