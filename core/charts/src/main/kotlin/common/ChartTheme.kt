package com.usesecuro.core.charts.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Default colors for every chart component, like Vico's `VicoTheme`. Components created with the
 * `remember*` functions read it, so charts follow the app theme (and dynamic color) for free.
 */
@Immutable
data class ChartTheme(
    val columnCartesianLayerColors: List<Color>,
    val lineCartesianLayerColors: List<Color>,
    val pieChartColors: List<Color>,
    /** Axis lines. */
    val lineColor: Color,
    /** Horizontal guidelines behind the data. */
    val guidelineColor: Color,
    val textColor: Color,
    val markerBackgroundColor: Color,
    val markerTextColor: Color,
    /** Behind the chart; used to ring marker indicators so they stand out. */
    val surfaceColor: Color,
)

/** A [ChartTheme] from the current Material 3 color scheme, like Vico's `rememberM3VicoTheme`. */
@Composable
fun rememberM3ChartTheme(
    columnCartesianLayerColors: List<Color> = with(MaterialTheme.colorScheme) {
        listOf(
            primary,
            secondary,
            tertiary
        )
    },
    lineCartesianLayerColors: List<Color> = columnCartesianLayerColors,
    pieChartColors: List<Color> = columnCartesianLayerColors,
    lineColor: Color = MaterialTheme.colorScheme.outlineVariant,
    guidelineColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    markerBackgroundColor: Color = MaterialTheme.colorScheme.inverseSurface,
    markerTextColor: Color = MaterialTheme.colorScheme.inverseOnSurface,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
): ChartTheme = remember(
    columnCartesianLayerColors,
    lineCartesianLayerColors,
    pieChartColors,
    lineColor,
    guidelineColor,
    textColor,
    markerBackgroundColor,
    markerTextColor,
    surfaceColor,
) {
    ChartTheme(
        columnCartesianLayerColors = columnCartesianLayerColors,
        lineCartesianLayerColors = lineCartesianLayerColors,
        pieChartColors = pieChartColors,
        lineColor = lineColor,
        guidelineColor = guidelineColor,
        textColor = textColor,
        markerBackgroundColor = markerBackgroundColor,
        markerTextColor = markerTextColor,
        surfaceColor = surfaceColor,
    )
}

@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalChartTheme = staticCompositionLocalOf<ChartTheme?> { null }

/** Overrides the chart colors for [content]; without it charts use [rememberM3ChartTheme]. */
@Composable
fun ProvideChartTheme(theme: ChartTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChartTheme provides theme, content = content)
}

@Composable
internal fun currentChartTheme(): ChartTheme {
    val provided = LocalChartTheme.current
    val fallback = rememberM3ChartTheme()
    return provided ?: fallback
}
