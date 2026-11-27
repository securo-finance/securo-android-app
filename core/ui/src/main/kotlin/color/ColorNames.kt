package com.usesecuro.core.ui.color

/**
 * A color's everyday name, for screen readers: a swatch read as "#3B82F6" said nothing. Hues are
 * named up to [upToHue] degrees, checked in order; washed-out or very dark colors are [GRAY].
 */
enum class ColorName(val upToHue: Float) {
    RED(15f),
    ORANGE(40f),
    YELLOW(65f),
    GREEN(170f),
    TEAL(190f),
    BLUE(250f),
    PURPLE(290f),
    PINK(335f),
    GRAY(0f),
}

/** Below this saturation or brightness a color reads as gray. */
private const val GRAY_LIMIT = 0.2f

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
