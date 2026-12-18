package com.usesecuro.feature.transactions.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowSwipeRulesTest {
    private val width = 1000f
    private val ltr = -1f
    private val rtl = 1f

    @Test
    fun deletingTakesHalfTheRowAndAShortPullSpringsBack() {
        // A short flick toward the start (a missed back gesture) lands back at rest, however fast.
        assertEquals(RowSwipe.Settled, rowSwipeAt(-200f, width, ltr, delete = true, review = true))
        assertEquals(RowSwipe.Settled, rowSwipeAt(-499f, width, ltr, delete = true, review = true))
        assertEquals(RowSwipe.Delete, rowSwipeAt(-500f, width, ltr, delete = true, review = true))
    }

    @Test
    fun markingReviewedActsSoonerThanDeleting() {
        assertEquals(RowSwipe.Settled, rowSwipeAt(399f, width, ltr, delete = true, review = true))
        assertEquals(RowSwipe.Review, rowSwipeAt(400f, width, ltr, delete = true, review = true))
    }

    @Test
    fun aSideThatDoesNothingNeverActs() {
        assertEquals(RowSwipe.Settled, rowSwipeAt(-900f, width, ltr, delete = false, review = true))
        assertEquals(RowSwipe.Settled, rowSwipeAt(900f, width, ltr, delete = true, review = false))
    }

    @Test
    fun rightToLeftMirrorsTheSides() {
        assertEquals(RowSwipe.Delete, rowSwipeAt(600f, width, rtl, delete = true, review = true))
        assertEquals(RowSwipe.Review, rowSwipeAt(-600f, width, rtl, delete = true, review = true))
    }

    @Test
    fun aRowNotLaidOutOrAtRestIsSettled() {
        assertEquals(RowSwipe.Settled, rowSwipeAt(Float.NaN, width, ltr, delete = true, review = true))
        assertEquals(RowSwipe.Settled, rowSwipeAt(0f, width, ltr, delete = true, review = true))
        assertEquals(RowSwipe.Settled, rowSwipeAt(-600f, 0f, ltr, delete = true, review = true))
    }

    @Test
    fun theEdgeBandIsTheBackGestureZonePlusAMargin() {
        assertEquals(130f, edgeGuardWidth(gestureInset = 70f, margin = 60f))
        // Three-button navigation has no back gesture: rows swipe from edge to edge.
        assertEquals(0f, edgeGuardWidth(gestureInset = 0f, margin = 60f))
    }

    @Test
    fun aTouchInsideEitherBandIsIgnoredAndTheMiddleSwipes() {
        val window = 1080f
        assertTrue(startsInEdgeGuard(x = 100f, windowWidth = window, leftGuard = 130f, rightGuard = 130f))
        assertTrue(startsInEdgeGuard(x = 1000f, windowWidth = window, leftGuard = 130f, rightGuard = 130f))
        assertFalse(startsInEdgeGuard(x = 540f, windowWidth = window, leftGuard = 130f, rightGuard = 130f))
        assertFalse(startsInEdgeGuard(x = 940f, windowWidth = window, leftGuard = 130f, rightGuard = 130f))
        // Without bands nothing is ignored, not even the outermost pixel.
        assertFalse(startsInEdgeGuard(x = 0f, windowWidth = window, leftGuard = 0f, rightGuard = 0f))
        assertFalse(startsInEdgeGuard(x = 1079f, windowWidth = window, leftGuard = 0f, rightGuard = 0f))
    }
}
