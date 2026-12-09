package com.usesecuro.core.ui.transition

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import com.usesecuro.core.designsystem.component.isWideWindow
import com.usesecuro.core.designsystem.theme.EffectsMotion
import com.usesecuro.core.designsystem.theme.dims

/**
 * Material's container transform: a button grows into the screen it opens, and the screen shrinks
 * back into it on the way out, so the user sees where the new screen came from and where it goes.
 *
 * The source (the button) and the target (the screen) share a key. A screen opts in through its
 * navigation entry's metadata ([target]); the app lays the screen's surface out with
 * [containerTransformTarget]. When the screen opens from anywhere else (no source on the screen
 * underneath), nothing matches and the screen enters the usual way.
 */
object ContainerTransform {
    /** The navigation entry metadata that names the key a screen grows from. */
    const val METADATA_KEY: String = "securo.containerTransform"

    /** The key of the "add transaction" buttons, which grow into a new transaction's form. */
    const val NEW_TRANSACTION: String = "securo.containerTransform.newTransaction"

    /** The key of a transaction's row in a list, which grows into that transaction's form. */
    fun transaction(id: String): String = "securo.containerTransform.transaction.$id"

    /** The key of an account's row or tile in a list, which grows into that account's detail. */
    fun account(id: String): String = "securo.containerTransform.account.$id"

    /** The key of a budget's card in Plan, which grows into that budget's editor. */
    fun budget(id: String): String = "securo.containerTransform.budget.$id"

    /** The key of a recurring rule's row in Plan, which grows into that rule's editor. */
    fun recurring(id: String): String = "securo.containerTransform.recurring.$id"

    /** The key of a goal's row or card in Plan, which grows into that goal's editor. */
    fun goal(id: String): String = "securo.containerTransform.goal.$id"

    /** The key of a holding's row or tile in Wealth, which grows into that asset's detail. */
    fun asset(id: String): String = "securo.containerTransform.asset.$id"

    /** The key of a trade's row or tile (an asset's detail, Wealth's Transactions), which grows into its editor. */
    fun trade(id: String): String = "securo.containerTransform.trade.$id"

    /** The key of a payee's row in Setup, which grows into that payee's detail. */
    fun payee(id: String): String = "securo.containerTransform.payee.$id"

    /** The key of a split group's row in Setup, which grows into that group's detail. */
    fun group(id: String): String = "securo.containerTransform.group.$id"

    /** The key of a rule's row in Setup, which grows into that rule's editor. */
    fun rule(id: String): String = "securo.containerTransform.rule.$id"

    /** The key of a category's row in Setup, which grows into that category's editor. */
    fun category(id: String): String = "securo.containerTransform.category.$id"

    /** Entry metadata for a screen that grows out of the source sharing [key]. */
    fun target(key: String): Map<String, Any> = mapOf(METADATA_KEY to key)
}

/**
 * The layout that draws the moving container ([shared]) and the transition of the screen it's on
 * ([screen]); provided by the app around every screen.
 */
@Immutable
class ContainerTransformScope(
    val shared: SharedTransitionScope,
    val screen: AnimatedVisibilityScope,
)

/** The [ContainerTransformScope] of the current screen; `null` outside the app's navigation (previews). */
val LocalContainerTransformScope = compositionLocalOf<ContainerTransformScope?> { null }

/**
 * The bounds move on the default spatial spring of the standard scheme, like every other screen
 * transition: this is a full-screen surface, and an overshoot would push it past the screen edges.
 */
private val containerBounds = BoundsTransform { _, _ ->
    spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS, Rect.VisibilityThreshold)
}

/**
 * The modifier for a button that grows into the screen marked with the same [key]. Put it on the
 * button itself (its outermost modifier). Off while [enabled] is false (a button hidden by a scroll
 * must not be where a screen grows from) and on wide windows, where the screen opens beside the list.
 */
@Composable
fun containerTransformSource(key: String, enabled: Boolean = true): Modifier {
    val scope = LocalContainerTransformScope.current
    if (scope == null || !enabled || isWideWindow()) return Modifier
    val shape = MaterialTheme.shapes.large
    return with(scope.shared) {
        Modifier.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = scope.screen,
            enter = fadeIn(EffectsMotion.fade),
            exit = fadeOut(EffectsMotion.fadeOut),
            boundsTransform = containerBounds,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

/**
 * The modifier for the surface of a screen that grows out of the source sharing [key]: while it
 * grows, its corners go from the button's to square, so the button visibly becomes the screen.
 *
 * The sheet itself never fades: a half-transparent sheet over the list mixes the form's title and
 * the list's rows into one unreadable frame. It grows solid, covering the row at once, and only
 * what is on it fades in ([containerTransformContent]) once it has room, Material's "fade through".
 */
@Composable
fun containerTransformTarget(key: String): Modifier {
    val scope = LocalContainerTransformScope.current ?: return Modifier
    val buttonCorner = MaterialTheme.dims.corner.large
    // 0 while the screen is still the button, 1 once it fills its place.
    val grown by scope.screen.transition.animateFloat(
        transitionSpec = { EffectsMotion.fade },
        label = "containerCorner",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
    val shape: Shape = RoundedCornerShape(buttonCorner * (1f - grown))
    return with(scope.shared) {
        Modifier.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = scope.screen,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = containerBounds,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

/**
 * The modifier for what sits on a growing screen's sheet (not the sheet): it shows only once the
 * sheet has grown past the row, so the form is never seen squeezed into a row's height, and it goes
 * first when the sheet shrinks back, so the row reappears clean.
 */
@Composable
fun containerTransformContent(): Modifier {
    val scope = LocalContainerTransformScope.current ?: return Modifier
    val shown by scope.screen.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(CONTENT_FADE_IN_MILLIS, delayMillis = CONTENT_FADE_IN_DELAY_MILLIS)
            } else {
                tween(CONTENT_FADE_OUT_MILLIS)
            }
        },
        label = "containerContent",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
    return Modifier.graphicsLayer { alpha = shown }
}

/** The content fades in over the second half of the growth and out at once on the way back. */
private const val CONTENT_FADE_IN_DELAY_MILLIS = 120
private const val CONTENT_FADE_IN_MILLIS = 200
private const val CONTENT_FADE_OUT_MILLIS = 90

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
