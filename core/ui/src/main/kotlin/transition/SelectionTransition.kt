package com.usesecuro.core.ui.transition

import com.usesecuro.core.designsystem.theme.DISABLED_ALPHA
import com.usesecuro.core.designsystem.theme.EffectsMotion
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloatAsState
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
 * The fade of the parts that swap or dim with a selection mode: the default effects spring of
 * Material's standard motion scheme. A spring has no fixed duration, so leaving selection right
 * after entering it carries on from where the parts are instead of restarting a clock.
 */
val selectionFade: FiniteAnimationSpec<Float> = EffectsMotion.fade

/** How the parts that come and go with a selection mode open and close: the default spatial spring. */
private val selectionSize: FiniteAnimationSpec<IntSize> =
    spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS, IntSize.VisibilityThreshold)

/**
 * How a part that comes with (or goes away for) a selection mode appears: it opens from its top
 * edge while fading in, so the list below it moves smoothly instead of jumping. Bars and headers
 * that swap places on entering or leaving selection (the hub's title bar and tabs, the month strip
 * and filter chips, the selection bar) all use this pair, so they move together.
 */
fun selectionEnter(): EnterTransition =
    expandVertically(selectionSize, expandFrom = Alignment.Top) + fadeIn(selectionFade)

/** The way out of [selectionEnter]: it closes toward its top edge while fading out. */
fun selectionExit(): ExitTransition =
    shrinkVertically(selectionSize, shrinkTowards = Alignment.Top) + fadeOut(selectionFade)

/**
 * The alpha of a part that stays in place but is off during a selection mode (a screen's tabs,
 * which also turn `enabled = false`): it dims to [DISABLED_ALPHA] and back with the selection.
 * Apply it in a `graphicsLayer`.
 */
@Composable
fun selectionDimmedAlpha(dimmed: Boolean): Float {
    val alpha by animateFloatAsState(
        targetValue = if (dimmed) DISABLED_ALPHA else 1f,
        animationSpec = selectionFade,
        label = "selectionDimmed",
    )
    return alpha
}

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
