package com.usesecuro.core.ui.time

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.usesecuro.core.common.unit.MILLIS_PER_MINUTE
import com.usesecuro.core.common.unit.MINUTES_PER_HOUR
import kotlinx.coroutines.delay

/** The wall clock in epoch millis; provide a fixed one in tests and previews. */
fun interface WallClock {
    fun nowMillis(): Long
}

/** The clock "Updated N minutes ago" lines count from. */
val LocalWallClock = staticCompositionLocalOf { WallClock(System::currentTimeMillis) }

/** How long ago something was fetched, as an "Updated …" line says it. */
sealed interface UpdatedAgo {
    /** Less than a minute ago (or a clock that runs behind the fetch). */
    data object JustNow : UpdatedAgo

    /** [minutes] whole minutes ago, under an hour. */
    data class Minutes(val minutes: Int) : UpdatedAgo

    /** An hour or more ago: the line shows the fetch's date and time instead. */
    data object At : UpdatedAgo
}

/** Pure: what to say about a fetch at [fetchedAt] when the clock reads [now] (both epoch millis). */
fun updatedAgo(fetchedAt: Long, now: Long): UpdatedAgo {
    val minutes = ((now - fetchedAt) / MILLIS_PER_MINUTE).coerceAtLeast(0)
    return when {
        minutes < 1 -> UpdatedAgo.JustNow
        minutes < MINUTES_PER_HOUR -> UpdatedAgo.Minutes(minutes.toInt())
        else -> UpdatedAgo.At
    }
}

/**
 * Millis from [now] until the next whole minute since [fetchedAt], when the line's text changes;
 * `null` once the line shows the fetch's date and time, which no longer changes.
 */
fun millisUntilUpdatedAgoChanges(fetchedAt: Long, now: Long): Long? =
    if (updatedAgo(fetchedAt, now) == UpdatedAgo.At) {
        null
    } else {
        MILLIS_PER_MINUTE - Math.floorMod(now - fetchedAt, MILLIS_PER_MINUTE)
    }

/**
 * [updatedAgo] for [fetchedAt], kept current: it re-reads [LocalWallClock] at each whole minute
 * since the fetch, and only while the screen is at least started (it doesn't tick in the background).
 */
@Composable
fun rememberUpdatedAgo(fetchedAt: Long): UpdatedAgo {
    val clock = LocalWallClock.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val initial = remember(fetchedAt, clock) { updatedAgo(fetchedAt, clock.nowMillis()) }
    val ago by produceState(initial, fetchedAt, clock, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = clock.nowMillis()
                value = updatedAgo(fetchedAt, now)
                delay(millisUntilUpdatedAgoChanges(fetchedAt, now) ?: break)
            }
        }
    }
    return ago
}
