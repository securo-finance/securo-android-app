package com.usesecuro.feature.transactions.ui

import kotlin.math.abs

/** Where a swiped transaction row is, or lands once let go. */
internal enum class RowSwipe { Settled, Delete, Review }

/**
 * Where a row pulled [offset] pixels sideways (positive is right) lands when let go. Only how far
 * it was pulled counts, never how fast: a quick, short flick (a back gesture that missed the
 * screen's edge) springs back instead of deleting. Toward the start ([towardStart] is -1 left to
 * right, 1 right to left) deletes past half the row; toward the end, which only marks the row
 * reviewed and deletes nothing, acts a little sooner.
 */
internal fun rowSwipeAt(offset: Float, width: Float, towardStart: Float, delete: Boolean, review: Boolean): RowSwipe {
    if (width <= 0f || offset.isNaN() || offset == 0f) return RowSwipe.Settled
    val travel = abs(offset) / width
    return if (offset * towardStart > 0f) {
        if (delete && travel >= DELETE_THRESHOLD_FRACTION) RowSwipe.Delete else RowSwipe.Settled
    } else {
        if (review && travel >= REVIEW_THRESHOLD_FRACTION) RowSwipe.Review else RowSwipe.Settled
    }
}

/**
 * How wide the band along one side of the screen is where a touch never swipes a row: the system's
 * back-gesture zone on that side ([gestureInset]) plus [margin], so a back gesture that starts a
 * little inside the zone still goes back instead of deleting. Without gesture navigation (three
 * buttons) there is no zone and rows swipe from edge to edge.
 */
internal fun edgeGuardWidth(gestureInset: Float, margin: Float): Float =
    if (gestureInset > 0f) gestureInset + margin else 0f

/** Whether a touch at [x] (in the window) starts inside one of the side bands of [edgeGuardWidth]. */
internal fun startsInEdgeGuard(x: Float, windowWidth: Float, leftGuard: Float, rightGuard: Float): Boolean =
    x < leftGuard || x > windowWidth - rightGuard

/** How far across the row a swipe toward Delete must go before letting go deletes. */
internal const val DELETE_THRESHOLD_FRACTION = 0.5f

/** How far across the row a swipe toward "Mark reviewed" must go before letting go marks it. */
internal const val REVIEW_THRESHOLD_FRACTION = 0.4f
