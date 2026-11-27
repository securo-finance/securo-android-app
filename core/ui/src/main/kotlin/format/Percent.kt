package com.usesecuro.core.ui.format

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/** `42%`, or `4.5%` below 10% so small shares stay distinguishable. */
fun formatPercent(fraction: Double, locale: Locale): String =
    isolateLtr(percentText(fraction, locale), locale)

/** `+12%` or `−8%` (a true minus sign, easier to read than a hyphen). */
fun formatChange(fraction: Double, locale: Locale): String {
    val magnitude = percentText(abs(fraction), locale)
    return isolateLtr(if (fraction >= 0) "+$magnitude" else "−$magnitude", locale)
}

private fun percentText(fraction: Double, locale: Locale): String =
    NumberFormat.getPercentInstance(locale)
        .apply { maximumFractionDigits = if (abs(fraction) < ONE_DECIMAL_BELOW) 1 else 0 }
        .format(fraction)

/** Below 10% a percentage keeps one decimal ("4.5%"); from there on, none ("45%"). */
private const val ONE_DECIMAL_BELOW = 0.1
