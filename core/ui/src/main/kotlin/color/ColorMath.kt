package com.usesecuro.core.ui.color

import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** A full turn of the hue wheel, in degrees. */
const val HUE_DEGREES = 360f

/** The wheel has six 60° sectors: red, yellow, green, cyan, blue, magenta. */
private const val HUE_SECTORS = 6
private const val SECTOR_DEGREES = HUE_DEGREES / HUE_SECTORS

/** Where green and blue start on the wheel, in sectors (red is 0). */
private const val GREEN_SECTOR = 2f
private const val BLUE_SECTOR = 4f

private const val CHANNEL_MAX = 255
private const val CHANNEL_MASK = 0xFF
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8

/** `RRGGBB`: six hex digits after the `#`. */
private const val HEX_DIGITS = 6
private const val HEX_RADIX = 16
private const val OPAQUE = 0xFF000000

/** A color as hue (0–360), saturation and value (0–1), the axes of the spectrum picker. */
data class Hsv(val hue: Float, val saturation: Float, val value: Float)

/** `#RRGGBB` (Securo's color format) for [hsv]. */
fun Hsv.toHex(): String {
    val h = ((hue % HUE_DEGREES) + HUE_DEGREES) % HUE_DEGREES
    val c = value * saturation
    val x = c * (1 - abs((h / SECTOR_DEGREES) % 2 - 1))
    val m = value - c
    val sector = (h / SECTOR_DEGREES).toInt().coerceIn(0, HUE_SECTORS - 1)
    val (r, g, b) = listOf(
        Triple(c, x, 0f),
        Triple(x, c, 0f),
        Triple(0f, c, x),
        Triple(0f, x, c),
        Triple(x, 0f, c),
        Triple(c, 0f, x),
    )[sector]
    fun channel(v: Float) = ((v + m) * CHANNEL_MAX).roundToInt().coerceIn(0, CHANNEL_MAX)
    return "#%02X%02X%02X".format(Locale.ROOT, channel(r), channel(g), channel(b))
}

/** The hue, saturation and value of a `#RRGGBB` color; `null` if it isn't one. */
fun hsvOf(hex: String): Hsv? {
    val rgb = hex.removePrefix("#").takeIf { it.length == HEX_DIGITS }?.toIntOrNull(HEX_RADIX) ?: return null
    val r = (rgb shr RED_SHIFT and CHANNEL_MASK) / CHANNEL_MAX.toFloat()
    val g = (rgb shr GREEN_SHIFT and CHANNEL_MASK) / CHANNEL_MAX.toFloat()
    val b = (rgb and CHANNEL_MASK) / CHANNEL_MAX.toFloat()
    val max = maxOf(r, g, b)
    val delta = max - minOf(r, g, b)
    val hue = when {
        delta == 0f -> 0f
        max == r -> SECTOR_DEGREES * (((g - b) / delta) % HUE_SECTORS)
        max == g -> SECTOR_DEGREES * ((b - r) / delta + GREEN_SECTOR)
        else -> SECTOR_DEGREES * ((r - g) / delta + BLUE_SECTOR)
    }.let { if (it < 0) it + HUE_DEGREES else it }
    return Hsv(hue, if (max == 0f) 0f else delta / max, max)
}

/** `#RRGGBB` (Securo's color format) to an opaque color, or `null` if it isn't one. */
fun parseHexColor(hex: String?): Color? =
    hex?.removePrefix("#")?.takeIf { it.length == HEX_DIGITS }?.toLongOrNull(HEX_RADIX)?.let { Color(OPAQUE or it) }
