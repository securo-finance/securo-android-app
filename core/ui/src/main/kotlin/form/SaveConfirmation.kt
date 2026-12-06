package com.usesecuro.core.ui.form

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.theme.ConfirmMotion
import com.usesecuro.core.ui.R
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

/**
 * A Save button's label that turns into a check once the save has landed: the button the thumb
 * just pressed answers on the spot, before the form closes. The check grows on the one bouncy
 * spring of the app ([ConfirmMotion]) and TalkBack hears "Saved", so the motion never carries the
 * news alone.
 */
@Composable
fun SaveLabel(text: String, saved: Boolean, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = saved,
        modifier = modifier,
        contentAlignment = Alignment.Center,
        transitionSpec = {
            (fadeIn(ConfirmMotion.fadeIn) + scaleIn(ConfirmMotion.bounce, ConfirmMotion.INITIAL_SCALE)) togetherWith
                fadeOut(ConfirmMotion.fadeOut)
        },
        label = "saveLabel",
    ) { done ->
        if (done) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = stringResource(R.string.core_ui_saved),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Text(text)
        }
    }
}

/**
 * Waits while the save's confirmation shows, then returns so the form can close. Run it in a
 * composition's effect: Compose puts the system's animation speed in that coroutine's context, so
 * with "Remove animations" the form closes at once (the haptic and the returning list still say it
 * worked).
 */
suspend fun holdSaveConfirmation() {
    val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
    val millis = confirmationHoldMillis(scale)
    if (millis > 0) delay(millis)
}

/**
 * Closes a form once it is [done]. When a save finished it ([saved], not a delete), the phone gives
 * a Confirm haptic and the form holds while Save shows its check ([SaveLabel]), so every editor ends
 * its save the same way the transaction form does.
 */
@Composable
fun CloseWhenDone(done: Boolean, saved: Boolean, onDone: () -> Unit) {
    val currentOnDone by rememberUpdatedState(onDone)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(done) {
        if (!done) return@LaunchedEffect
        if (saved) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            holdSaveConfirmation()
        }
        currentOnDone()
    }
}

/** How long to hold a confirmation at the system animation [scale] (0 when animations are off). */
fun confirmationHoldMillis(scale: Float): Long =
    if (scale <= 0f) 0L else (ConfirmMotion.HOLD_MILLIS * scale.coerceAtMost(MAX_SCALE)).toLong()

/** Slowed animations (developer options) stretch the hold, but never past this factor. */
private const val MAX_SCALE = 10f
