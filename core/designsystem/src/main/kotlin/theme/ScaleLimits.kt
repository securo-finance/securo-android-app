package com.usesecuro.core.designsystem.theme

import android.util.DisplayMetrics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * The largest font scale the app follows. Android 14+ offers up to 200%; past this, rows of text
 * break apart. 130% still grows text noticeably for those who need it.
 */
const val MAX_FONT_SCALE = 1.3f

/**
 * The largest growth of text from both settings together: a larger "Display size" already
 * enlarges text, so the font scale followed is lower then (at the largest display size, about 115%).
 */
const val MAX_TOTAL_TEXT_SCALE = 1.5f

/** The largest font size Android offers (Android 14+); the worst case for large-text checks. */
const val LARGEST_FONT_SCALE = 2.0f

/**
 * From this font scale on, a row that puts an amount beside its text stacks the amount under the
 * text instead: side by side, the amount's column would leave the text too narrow to read.
 */
const val STACKED_ROW_FONT_SCALE = 1.5f

/** Whether text is large enough ([STACKED_ROW_FONT_SCALE]) for rows to stack their amount. */
@Composable
@ReadOnlyComposable
fun stacksRowAmounts(): Boolean = LocalDensity.current.fontScale >= STACKED_ROW_FONT_SCALE

/**
 * Text never grows past [maxFontScale], nor past [MAX_TOTAL_TEXT_SCALE] with the display size,
 * inside [content]; smaller settings are kept as they are.
 */
@Composable
fun CappedFontScale(maxFontScale: Float = MAX_FONT_SCALE, content: @Composable () -> Unit) {
    val current = LocalDensity.current
    val capped = remember(current, maxFontScale) {
        val displayScale = stableDensity()?.let { current.density / it } ?: 1f
        val limit = minOf(maxFontScale, MAX_TOTAL_TEXT_SCALE / displayScale).coerceAtLeast(1f)
        if (current.fontScale <= limit) current else Density(current.density, limit)
    }
    CompositionLocalProvider(LocalDensity provides capped, content = content)
}

/** The density without the "Display size" setting; `null` where unknown (tools). */
private fun stableDensity(): Float? =
    (DisplayMetrics.DENSITY_DEVICE_STABLE.toFloat() / DisplayMetrics.DENSITY_DEFAULT).takeIf { it > 0f }

/**
 * Draws [content] no larger than the phone's own size: the "Display size" setting and the font
 * size can't enlarge it (smaller settings are kept, so it never outgrows the space laid out for
 * it). For fixed chrome whose text has no room to grow, like the floating bar and the profile
 * avatar; screen readers still read it.
 */
@Composable
fun AtDefaultSize(content: @Composable () -> Unit) {
    val current = LocalDensity.current
    val limited = remember(current) {
        val density = stableDensity()?.let { minOf(current.density, it) } ?: current.density
        Density(density, minOf(current.fontScale, 1f))
    }
    CompositionLocalProvider(LocalDensity provides limited, content = content)
}
