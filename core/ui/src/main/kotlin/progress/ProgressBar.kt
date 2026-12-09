package com.usesecuro.core.ui.progress

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection

/**
 * A horizontal share bar (0 to 1), e.g. part of expenses or budget used. The fill grows from empty
 * the first time the bar shows and animates to new values ([rememberFirstShowFill]); the animated
 * value is read only while drawing, so it never recomposes.
 */
@Composable
fun ProgressBar(
    fraction: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val animated by rememberFirstShowFill(fraction.coerceIn(0f, 1f))
    Spacer(
        modifier = modifier.drawBehind {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(trackColor, cornerRadius = radius)
            val width = size.width * animated
            // Right-to-left (Hebrew): the fill starts from the right edge, not the left.
            val start = if (layoutDirection == LayoutDirection.Rtl) Offset(size.width - width, 0f) else Offset.Zero
            if (width > 0f) {
                drawRoundRect(color, topLeft = start, size = Size(width, size.height), cornerRadius = radius)
            }
        },
    )
}
