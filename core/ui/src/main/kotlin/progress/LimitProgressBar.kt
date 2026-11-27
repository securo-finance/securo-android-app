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
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.theme.SecuroTheme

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
 */
@Composable
fun LimitProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    projectedFraction: Float? = null,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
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
        },
    )
}

private const val ANIMATION_MILLIS = 600
