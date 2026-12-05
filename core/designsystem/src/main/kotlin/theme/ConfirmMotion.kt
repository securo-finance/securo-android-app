package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring

/**
 * The one place the app overshoots: confirming that something the user did has landed (a save).
 * Everything else runs the standard scheme with no bounce; here Material's expressive fast spatial
 * spring makes the end of the most frequent task feel finished (peak-end). A confirmation is
 * brief: the form holds it for [HOLD_MILLIS], under the ~400 ms a response still feels immediate.
 */
object ConfirmMotion {
    /** Material 3 expressive fast spatial spring (androidx ExpressiveMotionTokens). */
    val bounce: FiniteAnimationSpec<Float> = spring(BOUNCE_DAMPING, BOUNCE_STIFFNESS)

    /** What the confirmation replaces leaves on the fast effects spring. */
    val fadeOut: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS)

    /** The confirmation fades in on the default effects spring while it grows. */
    val fadeIn: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS)

    /** The scale a confirmation mark grows from. */
    const val INITIAL_SCALE = 0.4f

    /** How long a form shows its confirmation before it closes, at the normal animation speed. */
    const val HOLD_MILLIS = 360L
}

private const val BOUNCE_DAMPING = 0.6f
private const val BOUNCE_STIFFNESS = 800f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_DEFAULT_STIFFNESS = 1600f
private const val EFFECTS_FAST_STIFFNESS = 3800f
