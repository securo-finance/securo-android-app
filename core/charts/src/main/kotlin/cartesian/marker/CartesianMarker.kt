package com.usesecuro.core.charts.cartesian.marker

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usesecuro.core.charts.cartesian.CartesianDrawingContext
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.Insets
import com.usesecuro.core.charts.common.component.Component
import com.usesecuro.core.charts.common.component.HorizontalPosition
import com.usesecuro.core.charts.common.component.LineComponent
import com.usesecuro.core.charts.common.component.ShapeComponent
import com.usesecuro.core.charts.common.component.TextComponent
import com.usesecuro.core.charts.common.component.VerticalPosition
import com.usesecuro.core.charts.common.component.rememberIndicatorComponent
import com.usesecuro.core.charts.common.component.rememberLineComponent
import com.usesecuro.core.charts.common.component.rememberTextComponent
import com.usesecuro.core.charts.common.currentChartTheme

/** Highlights the values at one x when the user touches the chart. Mirrors Vico's `CartesianMarker`. */
abstract class CartesianMarker internal constructor() {

    /** The values under the pointer. */
    class Target internal constructor(val index: Int, val canvasX: Float, val entries: List<Entry>) {
        class Entry internal constructor(
            val seriesIndex: Int,
            val value: Double,
            val color: Color,
            val canvasY: Float,
            internal val showsIndicator: Boolean,
        )
    }

    /** Space the marker needs above the data, so its label never covers it. */
    internal abstract fun topMargin(context: CartesianDrawingContext, measurer: TextMeasurer): Float

    internal abstract fun drawUnderLayers(context: CartesianDrawingContext, target: Target)

    internal abstract fun drawOverLayers(context: CartesianDrawingContext, target: Target, measurer: TextMeasurer)
}

/**
 * A label bubble above the data, a guideline, and indicators on the lines. Mirrors Vico's
 * `DefaultCartesianMarker`.
 */
class DefaultCartesianMarker(
    val label: TextComponent,
    val valueFormatter: ValueFormatter = ValueFormatter.default(),
    val indicator: ((Color) -> Component)? = null,
    val indicatorSize: Dp = 12.dp,
    val guideline: LineComponent? = null,
) : CartesianMarker() {

    private var lastText: CharSequence? = null
    private var lastLayout: TextLayoutResult? = null

    override fun topMargin(context: CartesianDrawingContext, measurer: TextMeasurer): Float {
        val sample = label.measure(measurer, "0")
        return label.height(context.scope, sample) + with(context.scope) { LabelGap.toPx() }
    }

    override fun drawUnderLayers(context: CartesianDrawingContext, target: Target) {
        guideline?.drawVertical(context.scope, target.canvasX, context.layerBounds.top, context.layerBounds.bottom)
    }

    override fun drawOverLayers(context: CartesianDrawingContext, target: Target, measurer: TextMeasurer) {
        val scope = context.scope
        indicator?.let { indicator ->
            val half = with(scope) { indicatorSize.toPx() } / 2
            for (entry in target.entries) {
                if (!entry.showsIndicator) continue
                indicator(entry.color).draw(scope, target.canvasX - half, entry.canvasY - half, target.canvasX + half, entry.canvasY + half)
            }
        }
        val text = valueFormatter.format(context, target)
        val layout = lastLayout?.takeIf { text == lastText } ?: label.measure(measurer, text, maxWidth = scope.size.width.toInt()).also {
            lastText = text
            lastLayout = it
        }
        // Keep the bubble on screen near the edges.
        val width = label.width(scope, layout)
        val x = (target.canvasX - width / 2).coerceIn(0f, (scope.size.width - width).coerceAtLeast(0f))
        label.draw(
            scope,
            layout,
            x = x,
            y = context.layerBounds.top - with(scope) { LabelGap.toPx() },
            horizontal = HorizontalPosition.End,
            vertical = VerticalPosition.Top,
        )
    }

    /** The label text. Mirrors Vico's `DefaultCartesianMarker.ValueFormatter`. */
    fun interface ValueFormatter {
        fun format(context: CartesianDrawingContext, target: Target): CharSequence

        companion object {
            /** Each value in its series color, separated by a dot. */
            fun default(
                valueFormatter: CartesianValueFormatter = CartesianValueFormatter.decimal(),
                colorCode: Boolean = true,
            ): ValueFormatter = ValueFormatter { context, target ->
                buildAnnotatedString {
                    target.entries.forEachIndexed { i, entry ->
                        if (i > 0) append("  ·  ")
                        val text = valueFormatter.format(context, entry.value)
                        if (colorCode) withStyle(SpanStyle(color = entry.color, fontWeight = FontWeight.SemiBold)) { append(text) } else append(text)
                    }
                }
            }
        }
    }

    private companion object {
        val LabelGap = 6.dp
    }
}

/** When the marker shows. Mirrors Vico's `CartesianMarkerController`. */
abstract class CartesianMarkerController internal constructor() {
    companion object {
        /** While a finger is down; slide to scrub. Lets vertical list scrolling win. */
        val ShowOnPress: CartesianMarkerController = object : CartesianMarkerController() {}

        /** A tap shows it, a tap on the same x hides it. */
        val ToggleOnTap: CartesianMarkerController = object : CartesianMarkerController() {}
    }
}

/** Inverse-surface bubble with rounded corners, as in Material tooltips. */
@Composable
fun rememberMarkerLabelComponent(
    style: TextStyle = TextStyle(color = currentChartTheme().markerTextColor, fontSize = 12.sp),
    background: Fill = Fill(currentChartTheme().markerBackgroundColor),
): TextComponent {
    val bubble = remember(background) { ShapeComponent(background, RoundedCornerShape(8.dp)) }
    return rememberTextComponent(style = style, padding = Insets.symmetric(horizontal = 8.dp, vertical = 4.dp), background = bubble)
}

@Composable
fun rememberDefaultCartesianMarker(
    label: TextComponent = rememberMarkerLabelComponent(),
    valueFormatter: DefaultCartesianMarker.ValueFormatter = remember { DefaultCartesianMarker.ValueFormatter.default() },
    indicator: ((Color) -> Component)? = rememberIndicatorComponent(),
    indicatorSize: Dp = 12.dp,
    guideline: LineComponent? = rememberLineComponent(
        fill = Fill(currentChartTheme().lineColor),
        thickness = 1.dp,
        dashLength = 3.dp,
        gapLength = 3.dp,
    ),
): DefaultCartesianMarker = remember(label, valueFormatter, indicator, indicatorSize, guideline) {
    DefaultCartesianMarker(label, valueFormatter, indicator, indicatorSize, guideline)
}
