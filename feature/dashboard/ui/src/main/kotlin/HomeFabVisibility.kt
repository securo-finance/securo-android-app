package com.usesecuro.feature.dashboard.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutBoundsHolder
import androidx.compose.ui.layout.onVisibilityChanged

/**
 * Whether Home's shortcut row is on screen. While it is, the + button steps aside: the row already
 * holds Expense one tap away, so a second way to the same form would only be one more thing to
 * read. Once the row scrolls away (or on Calendar, which has no row) the + button comes back, so
 * adding stays one tap from the thumb anywhere on Home.
 *
 * Each month page's row reports here; [viewport] is the area the months show in, so a row under the
 * tabs or on a month off to the side doesn't count.
 */
@Stable
internal class ShortcutsInView {
    private val shown = mutableStateMapOf<Any, Unit>()

    /** The area rows count as on screen in; put it on the months' pager with `Modifier.layoutBounds`. */
    val viewport = LayoutBoundsHolder()

    /** True while any month's shortcut row is at least half on screen. */
    val any: Boolean get() = shown.isNotEmpty()

    internal fun report(row: Any, visible: Boolean) {
        if (visible) shown[row] = Unit else shown.remove(row)
    }
}

internal val LocalShortcutsInView = staticCompositionLocalOf<ShortcutsInView?> { null }

/**
 * A modifier that tells the screen's [ShortcutsInView], if there is one, while the row it's on is on
 * screen; the row stops counting when it leaves the composition.
 */
@Composable
internal fun rememberShortcutsInViewReporter(): Modifier {
    val tracker = LocalShortcutsInView.current ?: return Modifier
    val row = remember { Any() }
    DisposableEffect(tracker, row) { onDispose { tracker.report(row, visible = false) } }
    return remember(tracker, row) {
        Modifier.onVisibilityChanged(
            minFractionVisible = SHORTCUTS_VISIBLE_FRACTION,
            viewportBounds = tracker.viewport,
        ) { visible -> tracker.report(row, visible) }
    }
}

/** How much of the row must show for it to count as on screen: half its height. */
private const val SHORTCUTS_VISIBLE_FRACTION = 0.5f
