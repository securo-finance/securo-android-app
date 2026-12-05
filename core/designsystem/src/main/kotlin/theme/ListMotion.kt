package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset

/**
 * How rows of a lazy list move when the list changes (a filter, a search, a review, a sync), for
 * `Modifier.animateItem(fadeInSpec, placementSpec, fadeOutSpec)`.
 *
 * Rows that leave go at once and the rows that stay glide into the space they free, so two rows
 * never show on top of each other (a fading row under a moving one reads as a glitch); new rows
 * fade in. Springs from Material's standard motion scheme (no overshoot, this is an operate
 * surface): placement on the default spatial spring, the fade on the default effects spring.
 * Springs follow an interrupted change (typing the next letter) from where the rows are. Compose
 * scales all of it by the system animation scale, so "Remove animations" turns it off.
 */
object ListMotion {
    val fadeIn: FiniteAnimationSpec<Float> = spring(EFFECTS_DAMPING, EFFECTS_DEFAULT_STIFFNESS)
    val placement: FiniteAnimationSpec<IntOffset> =
        spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS, IntOffset.VisibilityThreshold)
    val fadeOut: FiniteAnimationSpec<Float>? = null
}

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_DEFAULT_STIFFNESS = 1600f
