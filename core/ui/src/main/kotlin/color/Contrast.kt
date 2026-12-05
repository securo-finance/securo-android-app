package com.usesecuro.core.ui.color

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** WCAG's offset added to both luminances so pure black still has a ratio. */
private const val LUMINANCE_FLARE = 0.05f

/** Below this luminance a background reads as dark, so its foreground is lifted rather than deepened. */
private const val DARK_BACKGROUND_LUMINANCE = 0.4f

/** How far each step moves a color toward black or white while searching for enough contrast. */
private const val CONTRAST_STEP = 0.05f

/** WCAG 2.x contrast ratio between two opaque colors, from 1 (same) to 21 (black on white). */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + LUMINANCE_FLARE) / (minOf(la, lb) + LUMINANCE_FLARE)
}

/**
 * [color] as close to itself as possible while reaching [minRatio] against [background] (translucent
 * backgrounds are composited over [base] first): deepened on a light background, lifted on a dark one.
 * Keeps the hue, so a category still reads as its own color.
 */
fun readableOn(color: Color, background: Color, base: Color, minRatio: Float): Color {
    val behind = background.compositeOver(base)
    val target = if (behind.luminance() < DARK_BACKGROUND_LUMINANCE) Color.White else Color.Black
    var fraction = 0f
    var candidate = color.compositeOver(behind)
    while (contrastRatio(candidate, behind) < minRatio && fraction < 1f) {
        fraction = (fraction + CONTRAST_STEP).coerceAtMost(1f)
        candidate = lerp(color.compositeOver(behind), target, fraction)
    }
    return candidate
}
