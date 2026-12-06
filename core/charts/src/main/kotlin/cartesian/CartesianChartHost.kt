package com.usesecuro.core.charts.cartesian

import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianChartModelProducer
import com.usesecuro.core.charts.cartesian.marker.CartesianMarkerController
import kotlin.math.abs

/**
 * Shows a [CartesianChart] fed by a [CartesianChartModelProducer]; [placeholder] until the first
 * model arrives. Mirrors Vico's `CartesianChartHost`. Give it a size (e.g. a fixed height).
 */
@Composable
fun CartesianChartHost(
    chart: CartesianChart,
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    animationSpec: AnimationSpec<Float>? = tween(UPDATE_ANIMATION_MILLIS),
    initialAnimationSpec: AnimationSpec<Float>? = animationSpec?.let { tween(DEFAULT_ANIMATION_MILLIS) },
    placeholder: @Composable BoxScope.() -> Unit = {},
) {
    val model by modelProducer.model.collectAsState()
    val current = model
    if (current == null) {
        Box(modifier, content = placeholder)
    } else {
        CartesianChartHost(chart, current, modifier, animationSpec, initialAnimationSpec)
    }
}

/**
 * Shows a [CartesianChart] with a fixed [model]; changing the model animates to it. The first draw
 * uses [initialAnimationSpec] (a slower entrance), later changes the shorter [animationSpec]; a null
 * [animationSpec] turns both off.
 *
 * Performance: the model is prepared once per change; animation frames and marker moves are read
 * only in the draw phase, so they redraw the canvas without recomposing or re-measuring anything.
 */
@Composable
fun CartesianChartHost(
    chart: CartesianChart,
    model: CartesianChartModel,
    modifier: Modifier = Modifier,
    animationSpec: AnimationSpec<Float>? = tween(UPDATE_ANIMATION_MILLIS),
    initialAnimationSpec: AnimationSpec<Float>? = animationSpec?.let { tween(DEFAULT_ANIMATION_MILLIS) },
) {
    val state = remember(chart) { CartesianChartState(chart) }
    val progress = remember(chart) { Animatable(1f) }
    val measurer = rememberTextMeasurer(cacheSize = TEXT_CACHE_SIZE)
    // Survives leaving and returning to the screen, so the entrance animation plays only once.
    var hasAppeared by rememberSaveable { mutableStateOf(false) }
    // Previews and screenshot tests render still frames: draw the chart finished, not at the start.
    val still = LocalInspectionMode.current
    // Effects don't run there either, so the model is handed over while composing.
    if (still) {
        remember(state, model) {
            state.setModel(model, 1f)
            model // what was handed over (remember mustn't return Unit)
        }
    }

    LaunchedEffect(state, model) {
        val first = state.model == null
        state.setModel(model, progress.value)
        val spec = when {
            still -> null
            !first -> animationSpec
            hasAppeared -> null
            else -> initialAnimationSpec
        }
        hasAppeared = true
        if (spec == null) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, spec)
        }
    }

    Spacer(
        modifier = modifier
            .markerInput(state, chart)
            .drawBehind { state.draw(this, progress.value, measurer) },
    )
}

private fun Modifier.markerInput(state: CartesianChartState, chart: CartesianChart): Modifier {
    if (chart.marker == null) return this
    return pointerInput(state, chart.markerController) {
        when (chart.markerController) {
            CartesianMarkerController.ToggleOnTap -> awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                val shown = state.markerX.floatValue
                val sameX = !shown.isNaN() && state.context.let {
                    it.xCount > 0 && it.indexAt(shown) == it.indexAt(up.position.x)
                }
                state.markerX.floatValue = if (sameX) Float.NaN else down.position.x
            }

            else -> awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                state.markerX.floatValue = down.position.x
                try {
                    while (true) {
                        // The final pass sees whether a scrolling parent took the gesture.
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.isConsumed) break
                        if (abs(change.position.x - change.previousPosition.x) > 0f) state.markerX.floatValue =
                            change.position.x
                    }
                } finally {
                    state.markerX.floatValue = Float.NaN
                }
            }
        }
    }
}

/** The first draw: data arriving, a one-time sweep the eye can follow. */
internal const val DEFAULT_ANIMATION_MILLIS = 500

/**
 * A change after that (another period, a filter): the person asked for it and waits to read the
 * result, so the morph is short, like other feedback to a tap.
 */
internal const val UPDATE_ANIMATION_MILLIS = 300
private const val TEXT_CACHE_SIZE = 64
