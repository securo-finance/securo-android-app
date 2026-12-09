package com.usesecuro.securoapp.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.usesecuro.core.ui.transition.isSettledOffScreen
import com.usesecuro.core.ui.transition.isSettledOnScreen

/**
 * Navigation 3's `dropUnlessResumed`, once for every screen of a back stack: a navigation (or
 * Back) only goes through when no screen is sliding. A double
 * tap on a row or a back arrow, or a tap while screens are still sliding, would otherwise push the
 * same screen twice or pop two screens.
 *
 * Add [decorator] to the stack's `NavDisplay`, and send its navigations through [navigate] and [back].
 *
 * Two checks, because neither is enough alone:
 * - every screen's transition is at rest (`isSettledOnScreen` / `isSettledOffScreen`), which covers
 *   a stack changed from elsewhere (the system back gesture, a section re-selected);
 * - [MIN_INTERVAL_MILLIS] since this guard's own last navigation. A screen being returned to sits
 *   at `PostExit → Visible`, not yet running, for its first frames: the same state a screen is left
 *   in, for good, after a cancelled predictive back gesture (which has to count as settled), so
 *   the transition alone can't tell a double tap from a tap after a cancelled gesture.
 */
internal class NavigationGuard {
    private val settled = HashMap<Any, State<Boolean>>()
    private var lastNavigationAt = Long.MIN_VALUE / 2

    val decorator: NavEntryDecorator<NavKey> = NavEntryDecorator(
        onPop = { contentKey -> settled.remove(contentKey) },
        decorate = { entry ->
            val transition = LocalNavAnimatedContentScope.current.transition
            val state = remember(transition) {
                // A screen at rest shown, or at rest gone but still composed, doesn't block.
                derivedStateOf { transition.isSettledOnScreen || transition.isSettledOffScreen }
            }
            DisposableEffect(entry.contentKey, state) {
                settled[entry.contentKey] = state
                onDispose { if (settled[entry.contentKey] === state) settled.remove(entry.contentKey) }
            }
            entry.Content()
        },
    )

    /**
     * Whether every screen on display has settled. While screens slide, both the leaving and the
     * arriving one are composed and at least one hasn't; once it ends only the settled top remains.
     * This needs no lookup of which screen is on top, so a screen that hasn't drawn yet can't slip by.
     */
    private fun allows(): Boolean =
        SystemClock.uptimeMillis() - lastNavigationAt >= MIN_INTERVAL_MILLIS && settled.values.all { it.value }

    /** Pushes [key] unless the top screen is still sliding; `true` when it did. */
    fun navigate(stack: MutableList<NavKey>, key: NavKey, replaceTop: Boolean = false): Boolean {
        if (!allows()) return false
        lastNavigationAt = SystemClock.uptimeMillis()
        if (replaceTop && stack.size > 1) stack[stack.lastIndex] = key else stack.add(key)
        return true
    }

    /** Pops the top screen (never the stack's first) unless it's still sliding. */
    fun back(stack: MutableList<NavKey>) {
        if (stack.size <= 1 || !allows()) return
        lastNavigationAt = SystemClock.uptimeMillis()
        stack.removeAt(stack.lastIndex)
    }

    private companion object {
        /**
         * A screen's slide spring (`ScreenMotion.slide`, damping 0.9, stiffness 700) is visually
         * settled in about 250 ms; plus a margin.
         */
        const val MIN_INTERVAL_MILLIS = 350L
    }
}

@Composable
internal fun rememberNavigationGuard(): NavigationGuard = remember { NavigationGuard() }
