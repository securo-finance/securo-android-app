package com.usesecuro.core.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp

/**
 * The width of "100%" in [style] and the current language: give it to a row's percentage
 * (`Modifier.widthIn(min = …)`, `TextAlign.End`) so every row's percentage sits in one column
 * whatever the amounts' widths (a share list after its amounts, a goal's progress).
 */
@Composable
fun percentColumnWidth(style: TextStyle): Dp {
    val locale = LocalLocale.current.platformLocale
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(style, locale, density) {
        with(density) { measurer.measure(formatPercent(1.0, locale), style).size.width.toDp() }
    }
}
