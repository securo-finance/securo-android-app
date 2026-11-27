package com.usesecuro.core.ui.transition

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Transition

/**
 * Whether a screen's enter/exit transition (Navigation 3's `LocalNavAnimatedContentScope`) is at
 * rest with the screen shown: it slid in, or a back gesture on it was cancelled.
 *
 * Not `currentState == Visible`: after a cancelled predictive back gesture Navigation 3 snaps the
 * scene back but leaves the screen's own transition at `currentState = PostExit`,
 * `targetState = Visible`, not running. The screen is fully shown, yet `currentState` stays
 * `PostExit` until its next transition, so a check on it would wait forever.
 *
 * While a back gesture is held the screen being left targets `PostExit` and the one underneath
 * hasn't reached `Visible`, so neither counts as settled.
 */
val Transition<EnterExitState>.isSettledOnScreen: Boolean
    get() = targetState == EnterExitState.Visible &&
        currentState != EnterExitState.PreEnter &&
        !isRunning

/** Whether the transition is at rest with the screen gone (exited, but still composed). */
val Transition<EnterExitState>.isSettledOffScreen: Boolean
    get() = targetState == EnterExitState.PostExit &&
        currentState == EnterExitState.PostExit &&
        !isRunning
