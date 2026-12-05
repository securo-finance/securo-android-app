package com.usesecuro.core.ui.progress

import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

/** Where a spending limit turns amber and red (spec section 6, rule 9). */
const val LIMIT_WARNING_FRACTION = 0.8f
const val LIMIT_OVER_FRACTION = 1.0f

/** Emerald under 80%, amber from 80%, rose from 100%, like the web's budget bars. */
@Composable
@ReadOnlyComposable
fun limitColor(fraction: Float): Color = when {
    fraction >= LIMIT_OVER_FRACTION -> SecuroTheme.extendedColors.expense
    fraction >= LIMIT_WARNING_FRACTION -> SecuroTheme.extendedColors.warning
    else -> SecuroTheme.extendedColors.income
}

/**
 * Spending against a limit (the spec's `ScProgressBar` for budgets). The solid part is what was
 * spent, colored by [limitColor]; the lighter part ahead of it is what is still expected
 * ([projectedFraction]). Both animate, read only while drawing.
 *
 * [paceFraction] draws a thin tick across the bar where spending would be today at an even pace
 * through the month (the web's spending-pace mark): a fill past the tick is ahead of pace.
 */
@Composable
fun LimitProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    projectedFraction: Float? = null,
    paceFraction: Float? = null,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val dims = MaterialTheme.dims
    val paceColor = MaterialTheme.colorScheme.onSurface.copy(alpha = PACE_MARK_ALPHA)
    val color = limitColor(fraction)
    val projectedColor = limitColor(projectedFraction ?: fraction).copy(alpha = 0.35f)
    val spent by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        tween(ANIMATION_MILLIS),
        label = "spent"
    )
    val projected by animateFloatAsState(
        (projectedFraction ?: 0f).coerceIn(0f, 1f),
        tween(ANIMATION_MILLIS),
        label = "projected"
    )
    Spacer(
        modifier = modifier.drawBehind {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(trackColor, cornerRadius = radius)
            // Right-to-left (Hebrew): every fill starts from the right edge.
            val rtl = layoutDirection == LayoutDirection.Rtl
            fun startFor(width: Float) = if (rtl) Offset(size.width - width, 0f) else Offset.Zero
            if (projected > spent) {
                val width = size.width * projected
                drawRoundRect(projectedColor, topLeft = startFor(width), size = Size(width, size.height), cornerRadius = radius)
            }
            if (spent > 0f) {
                val width = size.width * spent
                drawRoundRect(color, topLeft = startFor(width), size = Size(width, size.height), cornerRadius = radius)
            }
            if (paceFraction != null) {
                // A little taller than the bar, so it reads as "today" over any fill color.
                val stroke = dims.progress.stroke.toPx()
                val overhang = dims.spacing.xxs.toPx()
                val along = size.width * paceFraction.coerceIn(0f, 1f)
                val x = (if (rtl) size.width - along else along).coerceIn(stroke / 2f, size.width - stroke / 2f)
                drawLine(
                    paceColor,
                    start = Offset(x, -overhang),
                    end = Offset(x, size.height + overhang),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        },
    )
}

private const val ANIMATION_MILLIS = 600

/** The pace tick is a quiet guide, not a value, so it is softer than the content color. */
private const val PACE_MARK_ALPHA = 0.6f
