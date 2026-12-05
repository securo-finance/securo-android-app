package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith

/**
 * How the screen changes when the user picks another section in the bar or the rail: a fade-through.
 * Panes inside a section that are siblings too (Plan's Budgets · Recurring · Goals) use the same.
 *
 * Sections are siblings, not steps of a sequence, so nothing slides (a slide would say "next" or
 * "back"). The leaving section fades out quickly on the fast effects spring; the arriving one fades
 * in on the default effects spring while growing from [INITIAL_SCALE] on the default spatial spring,
 * so the eye lands on the new content instead of reading two screens mixed. No overshoot: this is
 * an operate surface. Compose scales all of it by the system animation scale, so "Remove
 * animations" turns the switch back into a cut.
 */
object SectionMotion {
    val fadeIn: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS)
    val scaleIn: FiniteAnimationSpec<Float> = spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS)
    val fadeOut: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS)

    /** The scale the arriving section grows from (Material's fade-through). */
    const val INITIAL_SCALE = 0.92f

    /** The fade-through for an `AnimatedContent` keyed by the selected section. */
    fun transition(): ContentTransform =
        (fadeIn(fadeIn) + scaleIn(scaleIn, initialScale = INITIAL_SCALE)) togetherWith fadeOut(fadeOut)
}

/**
 * Opacity changes of parts that come and go inside a screen (the section bar, skeletons, a top bar
 * swapping with a selection bar): the default effects spring, or the fast one for what leaves.
 * A spring has no fixed duration, so a change reversed mid-way carries on from where it is.
 */
object EffectsMotion {
    val fade: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS)
    val fadeOut: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS)
}

/**
 * The pill behind the selected section's icon (bar and rail): it widens from its center on the
 * default spatial spring and fades in on the default effects spring, so the eye follows the
 * selection to the item just tapped. The one leaving narrows and fades the same way.
 */
object IndicatorMotion {
    val width: FiniteAnimationSpec<Float> = spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS)
    val fade: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS)

    /** The width the indicator starts from, as a fraction of its full width. */
    const val INITIAL_WIDTH = 0.5f
}

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_DEFAULT_STIFFNESS = 1600f
private const val EFFECTS_FAST_STIFFNESS = 3800f
