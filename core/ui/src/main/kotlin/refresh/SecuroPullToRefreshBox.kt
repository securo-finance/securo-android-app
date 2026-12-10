package com.usesecuro.core.ui.refresh

import kotlinx.coroutines.flow.dropWhile
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.util.lerp
import com.usesecuro.core.designsystem.R as DesignR
import com.usesecuro.core.designsystem.theme.ConfirmMotion
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SECURO_MARK_ASPECT
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * The app's pull-to-refresh: Material's [PullToRefreshBox] with [SecuroRefreshIndicator] in place
 * of the stock arrow. Same arguments as Material's, so a screen swaps one name for the other.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuroPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: PullToRefreshState = rememberPullToRefreshState(),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    // Tells a header above (LocalPullListener) while the pull shows, so moving back up reaches it.
    val listener = LocalPullListener.current
    if (listener != null) {
        val refreshing by rememberUpdatedState(isRefreshing)
        DisposableEffect(listener) { onDispose { listener.pulled(false) } }
        LaunchedEffect(state, listener) {
            snapshotFlow { !refreshing && state.distanceFraction > 0f }
                .distinctUntilChanged()
                // An idle box (another month's page) has nothing to say.
                .dropWhile { !it }
                .collect(listener::pulled)
        }
    }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        contentAlignment = contentAlignment,
        indicator = {
            SecuroRefreshIndicator(state, isRefreshing, Modifier.align(Alignment.TopCenter))
        },
        content = content,
    )
}

/**
 * The Securo mark in a ring, in the workspace color.
 *
 * - **Pulling:** the ring fills with the pull, and the mark grows and fades in with it, so the
 *   finger sees how far is left before letting go does something.
 * - **Armed:** at the threshold the mark settles to full size on [ConfirmMotion.bounce] and the
 *   phone gives one threshold tick, so the commit point is felt without looking.
 * - **Refreshing:** the ring turns indefinitely around the still mark. The spinning ring is the
 *   universal "working" signal; the mark is the brand, quiet, because this is seen several times
 *   a day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuroRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val color = MaterialTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current
    val fraction = { state.distanceFraction.coerceIn(0f, 1f) }
    val armed = isRefreshing || state.distanceFraction >= 1f
    val settle by animateFloatAsState(if (armed) 1f else ARMING_SCALE, ConfirmMotion.bounce, label = "markSettle")

    LaunchedEffect(state, isRefreshing) {
        if (isRefreshing) return@LaunchedEffect
        // Only a pull crossing the threshold ticks. Right after a refresh ends the indicator is
        // still at full distance for a frame: that first reading isn't a crossing.
        snapshotFlow { state.distanceFraction >= 1f }
            .distinctUntilChanged()
            .drop(1)
            .filter { it }
            .collect { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    }

    PullToRefreshDefaults.IndicatorBox(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        val ring = Modifier.fillMaxSize().padding(dims.spacing.xs)
        if (isRefreshing) {
            CircularProgressIndicator(
                modifier = ring,
                color = color,
                strokeWidth = dims.progress.stroke,
                trackColor = Color.Transparent,
                strokeCap = StrokeCap.Round,
            )
        } else {
            CircularProgressIndicator(
                progress = fraction,
                modifier = ring,
                color = color,
                strokeWidth = dims.progress.stroke,
                trackColor = Color.Transparent,
                strokeCap = StrokeCap.Round,
                gapSize = dims.spacing.none,
            )
        }
        Box(
            Modifier
                .width(dims.icon.small)
                .aspectRatio(MARK_ASPECT)
                .graphicsLayer {
                    val pulled = if (isRefreshing) 1f else fraction()
                    alpha = lerp(MARK_MIN_ALPHA, 1f, pulled)
                    val scale = lerp(MARK_MIN_SCALE, 1f, pulled) * settle
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Icon(
                painterResource(DesignR.drawable.core_designsystem_securo_logo),
                contentDescription = null,
                tint = color,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The mark's width ÷ height. */
private const val MARK_ASPECT = SECURO_MARK_ASPECT

/** How small and faint the mark starts as the pull begins. */
private const val MARK_MIN_SCALE = 0.5f
private const val MARK_MIN_ALPHA = 0.3f

/** The mark sits slightly under full size until the pull reaches the threshold. */
private const val ARMING_SCALE = 0.85f
