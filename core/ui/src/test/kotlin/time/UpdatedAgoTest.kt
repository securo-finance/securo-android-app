package com.usesecuro.core.ui.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdatedAgoTest {

    private val fetchedAt = 1_790_000_000_000L
    private val minute = 60_000L

    @Test
    fun underAMinuteIsJustNow() {
        assertEquals(UpdatedAgo.JustNow, updatedAgo(fetchedAt, fetchedAt))
        assertEquals(UpdatedAgo.JustNow, updatedAgo(fetchedAt, fetchedAt + minute - 1))
    }

    @Test
    fun aClockBehindTheFetchIsJustNow() {
        assertEquals(UpdatedAgo.JustNow, updatedAgo(fetchedAt, fetchedAt - 5 * minute))
    }

    @Test
    fun wholeMinutesUnderAnHourAreCounted() {
        assertEquals(UpdatedAgo.Minutes(1), updatedAgo(fetchedAt, fetchedAt + minute))
        assertEquals(UpdatedAgo.Minutes(3), updatedAgo(fetchedAt, fetchedAt + 3 * minute + 59_999))
        assertEquals(UpdatedAgo.Minutes(59), updatedAgo(fetchedAt, fetchedAt + 60 * minute - 1))
    }

    @Test
    fun anHourOrMoreShowsTheTime() {
        assertEquals(UpdatedAgo.At, updatedAgo(fetchedAt, fetchedAt + 60 * minute))
        assertEquals(UpdatedAgo.At, updatedAgo(fetchedAt, fetchedAt + 1_000 * minute))
    }

    @Test
    fun nextChangeIsAtTheNextWholeMinuteSinceTheFetch() {
        assertEquals(minute, millisUntilUpdatedAgoChanges(fetchedAt, fetchedAt))
        assertEquals(1L, millisUntilUpdatedAgoChanges(fetchedAt, fetchedAt + minute - 1))
        assertEquals(minute, millisUntilUpdatedAgoChanges(fetchedAt, fetchedAt + 2 * minute))
        assertEquals(20_000L, millisUntilUpdatedAgoChanges(fetchedAt, fetchedAt + 3 * minute + 40_000))
    }

    @Test
    fun aClockBehindTheFetchWaitsUntilTheFetchMinuteBoundary() {
        assertEquals(15_000L, millisUntilUpdatedAgoChanges(fetchedAt, fetchedAt - 15_000))
    }

    @Test
    fun theLastMinuteBeforeAnHourStillTicks() {
        assertEquals(1L, millisUntilUpdatedAgoChanges(fetchedAt, fetchedAt + 60 * minute - 1))
    }

    @Test
    fun noMoreChangesOnceTheTimeIsShown() {
        assertNull(millisUntilUpdatedAgoChanges(fetchedAt, fetchedAt + 60 * minute))
    }
}
