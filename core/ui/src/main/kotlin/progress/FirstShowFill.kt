package com.usesecuro.core.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode

/** How long a bar takes to fill from empty on its first show: data arriving, seen once. */
internal const val FILL_MILLIS = 600

/**
 * How long a bar takes to move from its old value to a new one (another month, a saved change): the
 * person caused it and waits to read it, so it is as short as other feedback to a tap.
 */
internal const val REFILL_MILLIS = 300

/** The fill's duration: the slow entrance only for a bar that never filled. */
internal fun fillMillis(alreadyFilled: Boolean): Int = if (alreadyFilled) REFILL_MILLIS else FILL_MILLIS

internal fun fillSpec(alreadyFilled: Boolean): AnimationSpec<Float> = tween(fillMillis(alreadyFilled))

/**
 * Where a bar's fill starts. A bar showing for the first time starts empty, so it grows to its value
 * and reads as data arriving. One that already filled (a row scrolled back into view, a screen
 * returned to) starts at its value, so nothing replays; so do previews and screenshot tests, which
 * draw one still frame.
 */
internal fun fillStart(target: Float, alreadyFilled: Boolean, still: Boolean): Float =
    if (alreadyFilled || still) target else 0f

/**
 * A bar's fill fraction (0 to 1): from empty to [target] the first time this bar shows, then from
 * where it is to each new [target]. "Already filled" is saved state, so it outlives the row leaving a
 * lazy list, the screen going under another and section switches. Compose scales the fill by the
 * system animation scale, so "Remove animations" shows the value at once. Read the result only while
 * drawing, so the fill never recomposes.
 */
@Composable
internal fun rememberFirstShowFill(target: Float): State<Float> {
    var filled by rememberSaveable { mutableStateOf(false) }
    val still = LocalInspectionMode.current
    val fill = remember { Animatable(fillStart(target, filled, still)) }
    LaunchedEffect(target) {
        fill.animateTo(target, fillSpec(filled))
        filled = true
    }
    return fill.asState()
}
