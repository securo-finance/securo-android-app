package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring

/**
 * A swiped row let go: it lands on its action, or springs back when it wasn't pulled far enough.
 * Material's standard spatial spring, like the rest of an operate surface.
 */
object SwipeMotion {
    /** The row landing on its action or back at rest. */
    val settle: FiniteAnimationSpec<Float> = spring(SWIPE_SPATIAL_DAMPING, SWIPE_SPATIAL_DEFAULT_STIFFNESS)
}

// Material 3 standard motion scheme (androidx StandardMotionTokens), spatial default.
private const val SWIPE_SPATIAL_DAMPING = 0.9f
private const val SWIPE_SPATIAL_DEFAULT_STIFFNESS = 700f
