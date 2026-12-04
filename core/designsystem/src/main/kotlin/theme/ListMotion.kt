package com.usesecuro.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

/**
 * How rows of a lazy list move when the list changes (a filter, a search, a review, a sync), for
 * `Modifier.animateItem(fadeInSpec, placementSpec, fadeOutSpec)`.
 *
 * Rows that leave go at once and the rows that stay glide into the space they free, so two rows
 * never show on top of each other (a fading row under a moving one reads as a glitch); new rows
 * fade in. Placement is a spring without bounce: it follows an interrupted change (typing the
 * next letter) smoothly. Compose scales all of it by the system animation scale, so "Remove
 * animations" turns it off.
 */
object ListMotion {
    val fadeIn: FiniteAnimationSpec<Float> = tween(FADE_IN_MILLIS)
    val placement: FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset.VisibilityThreshold,
    )
    val fadeOut: FiniteAnimationSpec<Float>? = null
}

private const val FADE_IN_MILLIS = 150
