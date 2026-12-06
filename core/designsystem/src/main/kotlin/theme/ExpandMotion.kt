package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize

/**
 * How a part that opens and closes in place moves (a card's details, a group of rows, "More
 * details" in a form), with the chevron that says which way it goes.
 *
 * The chevron turns half a turn instead of being swapped for its mirror, so the eye sees the
 * control answer the tap and reads the direction from the movement. The part unrolls downward from
 * the header (its first line shows first) on the default spatial spring while its content fades in on the default effects spring, and
 * on closing fades out on the fast one while it shrinks, so text never shows squeezed. No
 * overshoot: this is an operate surface. Compose scales all of it by the system animation scale,
 * so "Remove animations" turns it back into a cut.
 */
object ExpandMotion {
    /** The chevron's turn, in degrees. */
    val turn: FiniteAnimationSpec<Float> = spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS)

    /** How far the chevron turns when the part is open. */
    const val OPEN_ROTATION = 180f

    private val size: FiniteAnimationSpec<IntSize> =
        spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS, IntSize.VisibilityThreshold)

    /** For `AnimatedVisibility(enter = …)` of the part that opens. */
    fun enter(): EnterTransition =
        expandVertically(size, expandFrom = Alignment.Top) +
            fadeIn(spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS))

    /** For `AnimatedVisibility(exit = …)` of the part that closes. */
    fun exit(): ExitTransition =
        shrinkVertically(size, shrinkTowards = Alignment.Top) +
            fadeOut(spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS))
}

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_DEFAULT_STIFFNESS = 1600f
private const val EFFECTS_FAST_STIFFNESS = 3800f
