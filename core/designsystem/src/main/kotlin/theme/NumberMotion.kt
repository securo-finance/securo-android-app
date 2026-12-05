package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring

/**
 * How an amount changes in place (a balance after a save or a sync): the characters that changed
 * roll, up when the value grew and down when it fell, like an odometer; the rest stay still.
 *
 * Only on a change, never on first display, so opening a screen doesn't replay numbers. The roll
 * runs on Material's default spatial spring (standard scheme, no bounce: an operate surface), which
 * settles in about 300 ms, under the ~400 ms a response still feels immediate. Compose scales it by
 * the system animation scale, so "Remove animations" shows the new value at once.
 */
object NumberMotion {
    /** The roll's progress, 0 (old characters in place) to 1 (new characters in place). */
    val roll: AnimationSpec<Float> = spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS)
}

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
