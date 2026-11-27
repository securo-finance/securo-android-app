package com.usesecuro.core.charts.common

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How a shape is painted: a solid [color], a vertical gradient laid out over the drawn area, or any
 * [Brush]. Mirrors Vico's `Fill`.
 */
@Immutable
class Fill private constructor(
    val color: Color,
    private val gradientColors: List<Color>?,
    private val customBrush: Brush?,
) {
    constructor(color: Color) : this(color, null, null)

    constructor(brush: Brush) : this(Color.Unspecified, null, brush)

    /** A single color standing for this fill, e.g. for marker indicators. */
    val representativeColor: Color
        get() = when {
            color.isSpecified -> color
            gradientColors != null -> gradientColors.first()
            else -> Color.Unspecified
        }

    /** The brush to paint from [top] to [bottom]; `null` means paint [color]. */
    internal fun brush(top: Float, bottom: Float): Brush? =
        customBrush ?: gradientColors?.let { Brush.verticalGradient(it, startY = top, endY = bottom) }

    override fun equals(other: Any?): Boolean =
        this === other ||
            other is Fill && color == other.color && gradientColors == other.gradientColors && customBrush == other.customBrush

    override fun hashCode(): Int = (color.hashCode() * 31 + gradientColors.hashCode()) * 31 + customBrush.hashCode()

    companion object {
        val Transparent = Fill(Color.Transparent)

        /** A top-to-bottom gradient stretched over whatever it paints (e.g. the area under a line). */
        fun verticalGradient(colors: List<Color>): Fill {
            require(colors.size >= MIN_GRADIENT_COLORS) { "A gradient needs at least two colors" }
            return Fill(Color.Unspecified, colors, null)
        }

        fun verticalGradient(top: Color, bottom: Color): Fill = verticalGradient(listOf(top, bottom))
    }
}

/** Space around a component, in [Dp]. */
@Immutable
data class Insets(
    val start: Dp = 0.dp,
    val top: Dp = 0.dp,
    val end: Dp = 0.dp,
    val bottom: Dp = 0.dp,
) {
    companion object {
        val Zero = Insets()

        fun symmetric(horizontal: Dp = 0.dp, vertical: Dp = 0.dp) = Insets(horizontal, vertical, horizontal, vertical)
    }
}

private const val MIN_GRADIENT_COLORS = 2
