package com.usesecuro.core.ui.color

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** WCAG's offset added to both luminances so pure black still has a ratio. */
private const val LUMINANCE_FLARE = 0.05f

/** Below this luminance a background reads as dark, so its foreground is lifted rather than deepened. */
private const val DARK_BACKGROUND_LUMINANCE = 0.4f

/** WCAG 1.4.11's minimum for a non-text mark (a check, a ring) against what is behind it. */
const val MARK_MIN_CONTRAST = 3f

/** What a dark mark aims for, so it reads as plainly as body text and never looks like a stain. */
private const val INK_CONTRAST = 4.5f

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

/**
 * The color of a mark (a check) drawn on a solid [fill]: white where white reaches 3:1, otherwise a
 * deep shade of [fill]'s own hue reaching 4.5:1. On yellow, lime, teal or orange a white mark all but
 * vanishes; the deep shade stays readable and still belongs to the color it marks.
 */
fun markOn(fill: Color): Color {
    val solid = fill.copy(alpha = 1f)
    if (contrastRatio(Color.White, solid) >= MARK_MIN_CONTRAST) return Color.White
    var fraction = 0f
    var candidate = solid
    while (contrastRatio(candidate, solid) < INK_CONTRAST && fraction < 1f) {
        fraction = (fraction + CONTRAST_STEP).coerceAtMost(1f)
        candidate = lerp(solid, Color.Black, fraction)
    }
    return candidate
}
