package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring

/**
 * A one-time hint that shows a hidden gesture by doing a little of it: a swipeable row opens part
 * way, shows its action, and closes again. It waits for the screen to settle first, so it never
 * moves while the person is still finding their place, and it runs on the default spatial spring
 * of Material's standard scheme (no overshoot, like the rest of an operate surface).
 */
object HintMotion {
    /** The row opening part way and closing again. */
    val peek: FiniteAnimationSpec<Float> = spring(HINT_SPATIAL_DAMPING, HINT_SPATIAL_DEFAULT_STIFFNESS)

    /** After the list appears: past the screen's entrance and the first refresh. */
    const val DELAY_MILLIS = 900L

    /** How long the action stays in view before the row closes: long enough to read one word. */
    const val HOLD_MILLIS = 650L
}

// Material 3 standard motion scheme (androidx StandardMotionTokens), spatial default.
private const val HINT_SPATIAL_DAMPING = 0.9f
private const val HINT_SPATIAL_DEFAULT_STIFFNESS = 700f
