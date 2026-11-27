package com.usesecuro.core.ui.transition

import com.usesecuro.core.designsystem.theme.DISABLED_ALPHA
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.Alignment

/** How long the parts that come and go with a selection mode take to slide in or out. */
const val SELECTION_TRANSITION_MILLIS = 250

/**
 * How a part that comes with (or goes away for) a selection mode appears: it opens from its top
 * edge while fading in, so the list below it moves smoothly instead of jumping. Bars and headers
 * that swap places on entering or leaving selection (the hub's title bar and tabs, the month strip
 * and filter chips, the selection bar) all use this pair, so they move together.
 */
fun selectionEnter(): EnterTransition =
    expandVertically(tween(SELECTION_TRANSITION_MILLIS), expandFrom = Alignment.Top) +
            fadeIn(tween(SELECTION_TRANSITION_MILLIS))

/** The way out of [selectionEnter]: it closes toward its top edge while fading out. */
fun selectionExit(): ExitTransition =
    shrinkVertically(tween(SELECTION_TRANSITION_MILLIS), shrinkTowards = Alignment.Top) +
            fadeOut(tween(SELECTION_TRANSITION_MILLIS))

/**
 * The alpha of a part that stays in place but is off during a selection mode (a screen's tabs,
 * which also turn `enabled = false`): it dims to [DISABLED_ALPHA] and back with the selection.
 * Apply it in a `graphicsLayer`.
 */
@Composable
fun selectionDimmedAlpha(dimmed: Boolean): Float {
    val alpha by animateFloatAsState(
        targetValue = if (dimmed) DISABLED_ALPHA else 1f,
        animationSpec = tween(SELECTION_TRANSITION_MILLIS),
        label = "selectionDimmed",
    )
    return alpha
}
