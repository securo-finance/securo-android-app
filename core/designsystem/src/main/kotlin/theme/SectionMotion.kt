package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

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
 * Stepping between ordered siblings, like a calendar's months: Material's shared axis on X.
 *
 * Unlike sections, months have an order, so the motion says which way time went: the next month
 * comes in from the end side (the right, or the left in right-to-left layouts) while the one
 * leaving drifts the other way and fades out quickly. Only a short distance ([SLIDE_FRACTION] of
 * the width), so the eye reads a step, not a page being dragged. Springs, so arrows tapped in a row
 * carry on from where the last step is; the system animation scale turns it into a cut.
 */
object StepMotion {
    private val slide: FiniteAnimationSpec<IntOffset> =
        spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS, IntOffset.VisibilityThreshold)

    /** How far the content travels, as a fraction of its width. */
    const val SLIDE_FRACTION = 0.12f

    /**
     * Where the arriving content comes from: 1 from the right, -1 from the left. Later months come
     * from the end side: the right in left-to-right layouts, the left in right-to-left ones.
     */
    fun enterSide(forward: Boolean, rtl: Boolean): Int = if (forward != rtl) 1 else -1

    /**
     * The step for an `AnimatedContent` keyed by the shown month: [forward] when it moved later in
     * time; [rtl] mirrors the direction.
     */
    fun transition(forward: Boolean, rtl: Boolean): ContentTransform {
        val sign = enterSide(forward, rtl)
        fun distance(width: Int) = (width * SLIDE_FRACTION).toInt()
        return (
            slideInHorizontally(slide) { sign * distance(it) } +
                fadeIn(spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS))
            ) togetherWith (
            slideOutHorizontally(slide) { -sign * distance(it) } +
                fadeOut(spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS))
            )
    }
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
