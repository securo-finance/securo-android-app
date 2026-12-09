package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

/**
 * How a screen enters and leaves when the user goes forward or back.
 *
 * Springs from Material's standard motion scheme (androidx `StandardMotionTokens`), the same family
 * as [ListMotion]: movement on the default spatial spring, opacity on the effects springs. A spring
 * has no fixed duration, so a tap during a transition carries on from where the screen is instead
 * of restarting a 250 ms clock. The back gesture is the exception: the finger drives it, so it is
 * linear. No overshoot: this is an operate surface. Compose scales all of it by the system animation
 * scale, so "Remove animations" turns it off.
 */
object ScreenMotion {
    /** The screen moving in or out by a button or a tap (a fifth of the width). */
    val slide: FiniteAnimationSpec<IntOffset> =
        spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS, IntOffset.VisibilityThreshold)

    /** The arriving screen's fade. */
    val fadeIn: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS)

    /** The leaving screen's fade: quicker than the arrival, so the two never read as stacked. */
    val fadeOut: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS)

    /**
     * The leaving screen on a back gesture. The finger's progress seeks this transition, so it is
     * linear: the screen stays under the finger (a spring would run ahead of it). Letting go
     * finishes the rest in the same straight line.
     */
    val gestureSlide: FiniteAnimationSpec<IntOffset> = tween(GESTURE_MILLIS, easing = LinearEasing)

    /** The leaving screen's scale on a back gesture, linear for the same reason. */
    val gestureScale: FiniteAnimationSpec<Float> = tween(GESTURE_MILLIS, easing = LinearEasing)

    /** The scale a screen shrinks to as a predictive back gesture pulls it away. */
    const val PREDICTIVE_BACK_SCALE = 0.9f

    /** Screens slide in from a fifth of the width (with a fade), not the full width. */
    const val SLIDE_OFFSET_DIVISOR = 5
}

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_DEFAULT_STIFFNESS = 1600f
private const val EFFECTS_FAST_STIFFNESS = 3800f

/** How long the rest of a back gesture takes after the finger lets go, at most. */
private const val GESTURE_MILLIS = 300
