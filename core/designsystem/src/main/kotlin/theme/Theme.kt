package com.usesecuro.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = Indigo500,
    onPrimary = LightSurface,
    primaryContainer = Indigo50,
    onPrimaryContainer = Indigo600,
    // Selected chips and segmented buttons fill with the secondary container: the brand's tint,
    // not Material's baseline lilac.
    secondaryContainer = Indigo50,
    onSecondaryContainer = Indigo600,
    secondary = Violet500,
    onSecondary = LightSurface,
    tertiary = Emerald500,
    onTertiary = LightSurface,
    background = LightBackground,
    onBackground = LightForeground,
    surface = LightSurface,
    onSurface = LightForeground,
    surfaceVariant = LightMuted,
    onSurfaceVariant = LightMutedForeground,
    surfaceContainerLowest = LightSurface,
    // Cards: the raised surface. It was the page's own color, so the 35 cards using it vanished
    // while the Dashboard's (on `surface`) showed: one card color everywhere now.
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightMuted,
    // Notices, bubbles, snackbars and the refresh spinner: the brand's neutrals, not Material's
    // baseline lavender, which also dropped muted text below 4.5:1.
    surfaceContainerHigh = LightMuted,
    surfaceContainerHighest = LightBorder,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = Rose500,
    onError = LightSurface,
)

private val DarkColorScheme = darkColorScheme(
    primary = Indigo400,
    onPrimary = LightSurface,
    primaryContainer = Indigo950,
    onPrimaryContainer = Indigo300,
    secondaryContainer = Indigo950,
    onSecondaryContainer = Indigo300,
    secondary = Violet500,
    onSecondary = LightSurface,
    tertiary = Emerald500,
    onTertiary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkForeground,
    surface = DarkSurface,
    onSurface = DarkForeground,
    surfaceVariant = DarkMuted,
    onSurfaceVariant = DarkMutedForeground,
    surfaceContainerLowest = DarkSurface,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkMuted,
    surfaceContainerHigh = DarkMuted,
    surfaceContainerHighest = DarkBorder,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = Rose400,
    onError = DarkBackground,
)

/**
 * Securo's Material 3 theme. Dynamic color is off by default so the brand stays recognizable
 * (spec section 7); users can opt in from settings.
 */
@Composable
fun SecuroTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(
        LocalSecuroExtendedColors provides extendedColors,
        LocalDims provides Dims()
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SecuroTypography,
            shapes = SecuroShapes,
            content = content,
        )
    }
}

object SecuroTheme {
    val extendedColors: SecuroExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSecuroExtendedColors.current
}
