package com.usesecuro.core.ui.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

/**
 * Taps on the section bar's destination that is already open, while its first screen shows. Like
 * every navigation bar, that tap brings the section's first screen back to its top: the way home
 * from deep in a long list, without a long swipe.
 */
@Stable
class SectionReselections {
    var count by mutableIntStateOf(0)
        private set

    fun reselect() {
        count++
    }
}

/** Provided by the app shell for each section; `null` outside the sections (sign-in, previews). */
@Suppress("ComposeCompositionLocalUsage") // One per section, read by whichever list leads it.
val LocalSectionReselections = staticCompositionLocalOf<SectionReselections?> { null }

/** Scrolls [state] back to its top each time its section is reselected. */
@Composable
fun ScrollToTopOnReselect(state: LazyListState) = OnSectionReselected {
    if (state.firstVisibleItemIndex > NEAR_TOP_ITEMS) state.scrollToItem(NEAR_TOP_ITEMS)
    state.animateScrollToItem(0)
}

/** Scrolls [state] back to its top each time its section is reselected. */
@Composable
fun ScrollToTopOnReselect(state: LazyGridState) = OnSectionReselected {
    if (state.firstVisibleItemIndex > NEAR_TOP_ITEMS) state.scrollToItem(NEAR_TOP_ITEMS)
    state.animateScrollToItem(0)
}

/** Scrolls [state] back to its top each time its section is reselected. */
@Composable
fun ScrollToTopOnReselect(state: LazyStaggeredGridState) = OnSectionReselected {
    if (state.firstVisibleItemIndex > NEAR_TOP_ITEMS) state.scrollToItem(NEAR_TOP_ITEMS)
    state.animateScrollToItem(0)
}

/** Scrolls [state] back to its top each time its section is reselected. */
@Composable
fun ScrollToTopOnReselect(state: ScrollState) = OnSectionReselected { state.animateScrollTo(0) }

@Composable
private fun OnSectionReselected(action: suspend () -> Unit) {
    val reselections = LocalSectionReselections.current
    val latest by rememberUpdatedState(action)
    LaunchedEffect(reselections) {
        reselections?.taps()?.collect { latest() }
    }
}

/**
 * Each tap from the moment of collecting on: a list composed again (a pane switched back to) stays
 * where it was rather than replaying an older tap.
 */
internal fun SectionReselections.taps(): Flow<Unit> = snapshotFlow { count }.drop(1).map { }

/**
 * A list far down jumps to this many items from its top first, then glides the rest: the glide
 * still says "back to the top" without scrolling through every row on the way.
 */
private const val NEAR_TOP_ITEMS = 8
