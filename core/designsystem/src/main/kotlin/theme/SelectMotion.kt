package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntSize

/**
 * How a choice among options that stay on screen moves its mark (a color swatch's check and ring,
 * a filter chip's check).
 *
 * The new choice's mark grows in on the fast spatial spring while it fades in on the fast effects
 * spring, and the old choice's mark shrinks and fades out on the same springs at the same time, so
 * the eye follows the selection from one option to the other instead of seeing it jump. No
 * overshoot: picking an option is not a confirmation (that is [ConfirmMotion]'s save check). The
 * system animation scale turns it back into a cut.
 */
object SelectMotion {
    /** The mark's size, Material 3 standard fast spatial spring. */
    val scale: FiniteAnimationSpec<Float> = spring(SPATIAL_DAMPING, SPATIAL_FAST_STIFFNESS)

    /** The mark's opacity and the ring's color, Material 3 fast effects spring. */
    val fade: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS)

    /** A chip's width as its check comes and goes, on the same spring as the mark's size. */
    val size: FiniteAnimationSpec<IntSize> =
        spring(SPATIAL_DAMPING, SPATIAL_FAST_STIFFNESS, IntSize.VisibilityThreshold)

    /** The scale a mark grows from and shrinks back to. */
    const val INITIAL_SCALE = 0.5f
}

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_FAST_STIFFNESS = 1400f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_FAST_STIFFNESS = 3800f
