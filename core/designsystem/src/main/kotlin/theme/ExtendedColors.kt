package com.usesecuro.core.designsystem.theme

import android.annotation.SuppressLint
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Finance colors that have no Material 3 role. Read them with `SecuroTheme.extendedColors`. */
@Immutable
data class SecuroExtendedColors(
    val income: Color,
    val expense: Color,
    /** Budget reached 80% of its limit. */
    val warning: Color,
    /** Assets (holdings) figures, blue like the web's: never the workspace accent, which may read as income or expense. */
    val assets: Color,
    val chartSeries: List<Color>,
)

internal val LightExtendedColors = SecuroExtendedColors(
    income = Emerald500,
    expense = Rose500,
    warning = Amber500,
    assets = Blue600,
    chartSeries = listOf(Indigo500, Violet500, Emerald500, Amber500, Rose500),
)

internal val DarkExtendedColors = SecuroExtendedColors(
    income = Emerald500,
    expense = Rose400,
    warning = Amber500,
    assets = Blue400,
    chartSeries = listOf(Indigo400, Violet500, Emerald500, Amber500, Rose400),
)

@SuppressLint("ComposeCompositionLocalUsage")
internal val LocalSecuroExtendedColors = staticCompositionLocalOf { LightExtendedColors }
