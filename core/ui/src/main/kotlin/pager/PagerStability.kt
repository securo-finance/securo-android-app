package com.usesecuro.core.ui.pager

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

/**
 * Brings the pager back to a whole page when a scroll stops between two.
 *
 * Fast swipes can cancel a page's snap animation mid-flight (a new touch, a nested pager taking the
 * gesture, a fling cut short), leaving two half pages on screen for good: nothing moves a pager
 * that isn't scrolling. Once [state] has been still for [SETTLE_CHECK_DELAY] with its offset off a
 * page, this animates to the nearest one ([PagerState.currentPage]). The wait leaves room for a
 * fling that starts a frame after the finger lifts, so the snappy fling behavior keeps its target.
 */
fun Modifier.settleOnWholePage(state: PagerState): Modifier =
    this then SettleOnWholePageElement(state)

/**
 * Whether the pager is off a whole page: scrolling, snapping, or stopped between two. A pager inside
 * it shouldn't take new touches meanwhile (see `MonthPager`'s `parentPagerMoving`), so a quick
 * second swipe reaches the outer pager instead of fighting it.
 */
fun PagerState.isBetweenPages(): Boolean =
    isScrollInProgress || abs(currentPageOffsetFraction) > SETTLE_TOLERANCE

private data class SettleOnWholePageElement(val state: PagerState) :
    ModifierNodeElement<SettleOnWholePageNode>() {
    override fun create() = SettleOnWholePageNode(state)

    override fun update(node: SettleOnWholePageNode) {
        node.update(state)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SettleOnWholePageElement) return false
        return state == other.state
    }

    override fun hashCode(): Int {
        return state.hashCode()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "settleOnWholePage"
        properties["pagerState"] = state
    }
}

private class SettleOnWholePageNode(private var state: PagerState) : Modifier.Node() {
    private var watcher: Job? = null

    override fun onAttach() {
        watch()
    }

    override fun onDetach() {
        watcher = null
    }

    fun update(newState: PagerState) {
        if (newState == state) return
        state = newState
        watcher?.cancel()
        if (isAttached) watch()
    }

    private fun watch() {
        val pager = state
        watcher = coroutineScope.launch {
            // A new scroll cancels a pending check: only a pager that stays still is corrected.
            snapshotFlow { pager.isScrollInProgress }.collectLatest { scrolling ->
                if (!scrolling) {
                    delay(SETTLE_CHECK_DELAY)
                    if (!pager.isScrollInProgress && abs(pager.currentPageOffsetFraction) > SETTLE_TOLERANCE) {
                        pager.animateScrollToPage(pager.currentPage)
                    }
                }
            }
        }
    }
}

/** How long a pager stays still between pages before it's brought to the nearest one. */
private val SETTLE_CHECK_DELAY = 120.milliseconds

/** An offset (fraction of a page) below which the pager counts as on a page (float rounding). */
private const val SETTLE_TOLERANCE = 0.001f
