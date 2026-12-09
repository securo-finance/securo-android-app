package com.usesecuro.core.ui.color

/**
 * A color's everyday name, for screen readers: a swatch read as "#3B82F6" said nothing. Hues are
 * named up to [upToHue] degrees, checked in order; washed-out or very dark colors are [GRAY].
 *
 * The bins follow the palette the presets come from, so no two swatches of one picker share a
 * name: with eight names, amber and orange were both "Orange" and cyan and teal both "Teal".
 */
enum class ColorName(val upToHue: Float) {
    RED(15f),
    ORANGE(32f),
    AMBER(42f),
    YELLOW(65f),
    LIME(100f),
    GREEN(150f),
    EMERALD(168f),
    TEAL(182f),
    CYAN(195f),
    LIGHT_BLUE(208f),
    BLUE(232f),
    INDIGO(250f),
    VIOLET(265f),
    PURPLE(315f),
    PINK(345f),
    GRAY(0f),
}

/** Below this saturation or brightness a color reads as gray (slate's 28% included). */
private const val GRAY_LIMIT = 0.3f

/** The name of a `#RRGGBB` color, or `null` when [hex] isn't one. */
fun colorNameOf(hex: String): ColorName? {
    val hsv = hsvOf(hex) ?: return null
    return when {
        hsv.saturation < GRAY_LIMIT || hsv.value < GRAY_LIMIT -> ColorName.GRAY
        // Past pink the wheel comes back to red.
        else -> ColorName.entries.firstOrNull { it != ColorName.GRAY && hsv.hue < it.upToHue }
            ?: ColorName.RED
    }
}
