package com.usesecuro.core.ui.month

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.usesecuro.core.ui.refresh.LocalPullListener
import com.usesecuro.core.ui.refresh.PullListener
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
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

    /** Off, the header stays put and the content scrolls on its own (set by [HidingHeader]). */
    var enabled by mutableStateOf(true)
        internal set

    /**
     * More than half the header is gone: what it said (the month being read) needs another place
     * on screen, so the reader still knows where they are.
     */
    val mostlyHidden: Boolean
        get() = enabled && heightPx > 0f && offsetPx < -heightPx / 2

    private val settle = Animatable(0f)

    /**
     * A pull-to-refresh in the content is pulled down: a move back up puts the pull back first
     * (this header sees the drag before it does), and slides the header only once the pull is gone.
     */
    internal var contentPulled = false

    /** Moves the header by [delta] pixels within its range and returns how much it took. */
    fun slideBy(delta: Float): Float {
        if (!enabled) return 0f
        val before = offsetPx
        offsetPx = (offsetPx + delta).coerceIn(-heightPx, 0f)
        return offsetPx - before
    }

    /** Slides the header in or out in full, whichever end is nearer. */
    suspend fun settle() {
        if (!enabled || offsetPx == 0f || offsetPx == -heightPx) return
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
            if (available.y < 0f && contentPulled) Offset.Zero else Offset(0f, slideBy(available.y))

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
 * short scroll away rather than a fixed band. Without [enabled] the header stays in place; [enabled]
 * may change while the screen is open (the header slides back in), and the content keeps its state.
 *
 * [collapsed], when given, floats at the top of the content while most of the header is gone: a
 * short sign of what the header said, so leaving it never leaves the reader without their place.
 */
@Composable
internal fun HidingHeader(
    state: HidingHeaderState,
    enabled: Boolean,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    collapsed: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // The same layout either way: switching it on and off never rebuilds the content (its scroll).
    SideEffect { state.enabled = enabled }
    LaunchedEffect(enabled) { if (!enabled) state.show() }
    val pullListener = remember(state) { PullListener { state.contentPulled = it } }
    Box(modifier) {
        HidingHeaderLayout(state, header) {
            CompositionLocalProvider(LocalPullListener provides pullListener, content = content)
        }
        if (collapsed != null) {
            // Flips only when the header crosses its half, not on every pixel of the slide.
            val showCollapsed by remember(state) { derivedStateOf { state.mostlyHidden } }
            AnimatedVisibility(
                visible = showCollapsed,
                enter = fadeIn() + scaleIn(initialScale = COLLAPSED_INITIAL_SCALE),
                exit = fadeOut() + scaleOut(targetScale = COLLAPSED_INITIAL_SCALE),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = MaterialTheme.dims.spacing.s),
            ) { collapsed() }
        }
    }
}

@Composable
private fun HidingHeaderLayout(
    state: HidingHeaderState,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(header, content),
        modifier = Modifier
            // Clips only while the header is off its place, so a header in place draws as before.
            .graphicsLayer { clip = state.offsetPx != 0f }
            .nestedScroll(state.connection),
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

/** The collapsed sign grows from slightly smaller, so it reads as the header's short form. */
private const val COLLAPSED_INITIAL_SCALE = 0.85f
