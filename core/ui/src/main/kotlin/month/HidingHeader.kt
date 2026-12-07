package com.usesecuro.core.ui.month

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlin.math.roundToInt

/**
 * How far a [HidingHeader] has slid away: 0 when it shows in full, down to minus its height when it's
 * gone. The content's own scrolling moves it, before the content scrolls: reading down slides the
 * header out, and any move back up brings it in again at once, wherever the list is. A header left
 * halfway settles to the nearer end when the finger lifts.
 */
@Stable
internal class HidingHeaderState {
    var heightPx by mutableFloatStateOf(0f)
        internal set
    var offsetPx by mutableFloatStateOf(0f)
        private set

    private val settle = Animatable(0f)

    /** Moves the header by [delta] pixels within its range and returns how much it took. */
    fun slideBy(delta: Float): Float {
        val before = offsetPx
        offsetPx = (offsetPx + delta).coerceIn(-heightPx, 0f)
        return offsetPx - before
    }

    /** Slides the header in or out in full, whichever end is nearer. */
    suspend fun settle() {
        if (offsetPx == 0f || offsetPx == -heightPx) return
        animateTo(if (offsetPx < -heightPx / 2) -heightPx else 0f)
    }

    /** Brings the header back in full (a new month, a tap that returns to the top). */
    suspend fun show() {
        if (offsetPx != 0f) animateTo(0f)
    }

    private suspend fun animateTo(target: Float) {
        settle.snapTo(offsetPx)
        settle.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow)) { offsetPx = value }
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            Offset(0f, slideBy(available.y))

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            settle()
            return Velocity.Zero
        }
    }
}

@Composable
internal fun rememberHidingHeaderState(): HidingHeaderState = remember { HidingHeaderState() }

/**
 * A [header] over [content] that slides up out of the way while the content is read down and comes
 * back as soon as it's scrolled up: the content gets the header's height back, and the header is a
 * short scroll away rather than a fixed band. Without [enabled] it's a plain column.
 */
@Composable
internal fun HidingHeader(
    state: HidingHeaderState,
    enabled: Boolean,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Column(modifier) {
            header()
            Box(Modifier.fillMaxWidth().weight(1f)) { content() }
        }
        return
    }
    Layout(
        contents = listOf(header, content),
        modifier = modifier.clipToBounds().nestedScroll(state.connection),
    ) { (headerMeasurables, contentMeasurables), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val headerPlaceables = headerMeasurables.map { it.measure(loose.copy(maxHeight = Constraints.Infinity)) }
        val headerHeight = headerPlaceables.maxOfOrNull { it.height } ?: 0
        state.heightPx = headerHeight.toFloat()
        // Read here, in layout: sliding re-places and resizes, without composing anything again.
        val offset = state.offsetPx.coerceIn(-state.heightPx, 0f).roundToInt()
        val top = headerHeight + offset
        val contentHeight = (constraints.maxHeight - top).coerceAtLeast(0)
        val contentPlaceables = contentMeasurables.map {
            it.measure(loose.copy(minHeight = contentHeight, maxHeight = contentHeight))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            headerPlaceables.forEach { it.place(0, offset) }
            contentPlaceables.forEach { it.place(0, top) }
        }
    }
}
