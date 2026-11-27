package com.usesecuro.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Recolors the primary roles of the current theme with [accent] (the active workspace's color), so
 * buttons, the bar's selected item, switches and links follow the workspace. `null` keeps the theme.
 */
@Composable
fun AccentTheme(accent: Color?, content: @Composable () -> Unit) {
    // Always the same MaterialTheme call: content that moved between two call sites when the color
    // arrived would be rebuilt while the old copy still holds its saved-state keys (a crash).
    val base = MaterialTheme.colorScheme
    val scheme = remember(base, accent) { accent?.let(base::withAccent) ?: base }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** The primary roles built from [accent]: lighter in dark themes, darker when too pale for text on light ones. */
fun ColorScheme.withAccent(accent: Color): ColorScheme {
    val dark = background.luminance() < HALF
    val primary = when {
        dark -> lerp(accent, Color.White, DARK_PRIMARY_LIGHTEN)
        accent.luminance() > PALE_LUMINANCE -> lerp(accent, Color.Black, PALE_DARKEN)
        else -> accent
    }
    val onPrimary = if (primary.luminance() > HALF) Color.Black else Color.White
    val container = if (dark) lerp(accent, Color.Black, DARK_CONTAINER_DARKEN) else lerp(
        accent,
        Color.White,
        LIGHT_CONTAINER_LIGHTEN
    )
    val onContainer = if (dark) lerp(accent, Color.White, DARK_ON_CONTAINER_LIGHTEN) else lerp(
        accent,
        Color.Black,
        LIGHT_ON_CONTAINER_DARKEN
    )
    return copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        // Selected chips and segmented buttons use the secondary container: same tint as the accent.
        secondaryContainer = container,
        onSecondaryContainer = onContainer,
        inversePrimary = if (dark) lerp(accent, Color.Black, LIGHT_ON_CONTAINER_DARKEN) else lerp(
            accent,
            Color.White,
            DARK_PRIMARY_LIGHTEN
        ),
        surfaceTint = primary,
    )
}

private const val HALF = 0.5f
private const val PALE_LUMINANCE = 0.4f
private const val PALE_DARKEN = 0.3f
private const val DARK_PRIMARY_LIGHTEN = 0.3f
private const val DARK_CONTAINER_DARKEN = 0.65f
private const val DARK_ON_CONTAINER_LIGHTEN = 0.6f
private const val LIGHT_CONTAINER_LIGHTEN = 0.88f
private const val LIGHT_ON_CONTAINER_DARKEN = 0.35f
