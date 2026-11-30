package com.usesecuro.feature.transactions.ui

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember

/**
 * Keeps a list that sits at its top showing its newest row. Lazy lists hold on to the first
 * visible item by key, so a row added above it (a transaction just saved for today, a newer day
 * from a sync) would land out of sight, above the top. A list the user scrolled down keeps its place.
 *
 * @param newest the key of the list's first row, `null` while it has none.
 */
@Composable
internal fun KeepNewestRowInView(state: LazyGridState, newest: String?) {
    val atTop by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }
    }
    // Read while composing the new rows, so it is the position from before they are measured.
    val wasAtTop = atTop
    val shown = remember(state) { ShownTop() }
    SideEffect {
        // Applied in the coming measure pass, in place of keeping the old first row in place.
        if (showsNewTop(shown.key, newest, wasAtTop)) state.requestScrollToItem(0)
        shown.key = newest
    }
}

/** Whether a list showing [shownTop] first scrolls back to its top for a new first row [newTop]. */
internal fun showsNewTop(shownTop: String?, newTop: String?, wasAtTop: Boolean): Boolean =
    wasAtTop && newTop != null && newTop != shownTop

/** The first row the list was last composed with. */
private class ShownTop {
    var key: String? = null
}
