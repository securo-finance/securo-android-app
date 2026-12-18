package com.usesecuro.feature.transactions.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.theme.EffectsMotion
import com.usesecuro.core.designsystem.theme.HintMotion
import com.usesecuro.core.designsystem.theme.SwipeMotion
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What a sideways swipe on a transaction row does: toward the start deletes it (the app's Undo
 * snackbar follows), toward the end marks an unreviewed one reviewed and the row springs back.
 */
internal class RowSwipeActions(
    val onDelete: (Transaction) -> Unit = {},
    val onMarkReviewed: (Transaction) -> Unit = {},
    /** The one-time hint started: it isn't shown again on this phone. */
    val onHintShown: () -> Unit = {},
)

/**
 * The row that shows the one-time swipe hint: the first one on screen a swipe can delete, in a
 * phone's single-column list. Null once the hint ran (or a row was swiped) or when nothing applies.
 */
internal fun swipeHintRowId(days: List<List<Transaction>>, owed: Boolean): String? =
    if (!owed) null else days.asSequence().flatten().firstOrNull { it.canSwipeDelete }?.id

/** Whether a swipe can delete [this]: a series asks which part first, so it stays in its form. */
internal val Transaction.canSwipeDelete: Boolean get() = !isShared && installment?.seriesId == null

/** Whether a swipe can mark [this] reviewed: only rows still showing "New". */
internal val Transaction.canSwipeReview: Boolean get() = !isShared && !isRead

/**
 * [content] (a transaction row) with its swipe actions. Without [actions], or when neither applies,
 * it is the plain row. The same actions are offered to TalkBack as custom actions, since a swipe
 * isn't reachable there. Crossing the threshold ticks once, so the release point is felt.
 *
 * Two things keep a swipe from acting by accident. A touch that starts in the band along either
 * side of the screen where the system's back gesture lives never moves the row ([edgeGuardWidth]),
 * so a back gesture that misses the edge by a little does nothing instead of deleting. And letting
 * go acts only when the row was pulled far enough ([rowSwipeAt]), never because the flick was fast.
 */
@Composable
internal fun SwipeableTransactionRow(
    transaction: Transaction,
    actions: RowSwipeActions?,
    modifier: Modifier = Modifier,
    hint: Boolean = false,
    content: @Composable () -> Unit,
) {
    val delete = actions != null && transaction.canSwipeDelete
    val review = actions != null && transaction.canSwipeReview
    if (!delete && !review) {
        Box(modifier) { content() }
        return
    }
    val current by rememberUpdatedState(transaction)
    val currentActions by rememberUpdatedState(actions)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val towardStart = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -1f else 1f
    val state = remember { AnchoredDraggableState(RowSwipe.Settled) }
    var width by remember { mutableFloatStateOf(0f) }
    val landing = remember(delete, review, towardStart) {
        derivedStateOf { rowSwipeAt(state.offset, width, towardStart, delete, review) }
    }
    // Full-width anchors on the sides that act, physical (left/right), so right-to-left mirrors them.
    LaunchedEffect(state, width, delete, review, towardStart) {
        if (width > 0f) {
            state.updateAnchors(
                DraggableAnchors {
                    RowSwipe.Settled at 0f
                    if (delete) RowSwipe.Delete at towardStart * width
                    if (review) RowSwipe.Review at -towardStart * width
                },
            )
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { landing.value != RowSwipe.Settled }
            .distinctUntilChanged()
            .drop(1)
            .collect { armed -> if (armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.currentValue }.drop(1).collect { value ->
            when (value) {
                // The row leaves the list; Undo brings it back as it was.
                RowSwipe.Delete -> currentActions?.onDelete(current)
                // Reviewing keeps the row: it springs back first, then loses its "New" badge.
                // In that order, since the row shrinking mid-way would stop it half open.
                RowSwipe.Review -> scope.launch {
                    try {
                        state.animateTo(RowSwipe.Settled, SwipeMotion.settle)
                    } finally {
                        currentActions?.onMarkReviewed(current)
                    }
                }
                RowSwipe.Settled -> Unit
            }
        }
    }
    // On release the row lands where its distance says, whatever the finger's speed.
    val fling = remember(state) {
        snapFlingBehavior(
            snapLayoutInfoProvider = object : SnapLayoutInfoProvider {
                override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float = 0f

                override fun calculateSnapOffset(velocity: Float): Float {
                    val offset = state.offset
                    if (offset.isNaN()) return 0f
                    val target = state.anchors.positionOf(landing.value)
                    return if (target.isNaN()) -offset else target - offset
                }
            },
            decayAnimationSpec = exponentialDecay(),
            snapAnimationSpec = SwipeMotion.settle,
        )
    }
    // The one-time hint: the row opens part way toward Delete and closes, so the gesture is found.
    val peek = remember { Animatable(0f) }
    val peekDistance = with(LocalDensity.current) { MaterialTheme.dims.let { it.spacing.huge + it.spacing.xxl }.toPx() }
    val atRest by remember { derivedStateOf { state.offset.let { it.isNaN() || it == 0f } } }
    // Once started, the hint finishes here even though recording it stops the list from owing it.
    var hinting by remember { mutableStateOf(false) }
    if ((hint || hinting) && delete) {
        LaunchedEffect(atRest) {
            // A swipe of their own ends it: the row follows the finger alone.
            if (!atRest) {
                peek.snapTo(0f)
            } else if (!hinting) {
                peekOnce(peek, peekDistance) {
                    hinting = true
                    currentActions?.onHintShown()
                }
            }
        }
    }
    // The back gesture's band on each side, plus a margin for a gesture that starts a little inside.
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val gestures = WindowInsets.systemGestures
    val margin = with(density) { MaterialTheme.dims.spacing.xl.toPx() }
    val leftGuard = edgeGuardWidth(gestures.getLeft(density, layoutDirection).toFloat(), margin)
    val rightGuard = edgeGuardWidth(gestures.getRight(density, layoutDirection).toFloat(), margin)
    val windowWidth = LocalWindowInfo.current.containerSize.width.toFloat()
    val rowLeft = remember { mutableFloatStateOf(0f) }
    val shown by remember(towardStart) {
        derivedStateOf {
            val pulled = state.offset
            when {
                peek.value != 0f -> RowSwipe.Delete
                pulled.isNaN() || pulled == 0f -> RowSwipe.Settled
                pulled * towardStart > 0f -> RowSwipe.Delete
                else -> RowSwipe.Review
            }
        }
    }
    val deleteLabel = stringResource(R.string.feature_transactions_ui_delete)
    val reviewLabel = stringResource(R.string.feature_transactions_ui_mark_reviewed)
    Box(
        modifier
            .semantics {
                customActions = listOfNotNull(
                    CustomAccessibilityAction(reviewLabel) { actions?.onMarkReviewed(current); true }.takeIf { review },
                    CustomAccessibilityAction(deleteLabel) { actions?.onDelete(current); true }.takeIf { delete },
                )
            }
            .ignoreSwipesFromScreenEdges(leftGuard, rightGuard, windowWidth, rowLeft)
            .onSizeChanged { width = it.width.toFloat() }
            .anchoredDraggable(
                state = state,
                reverseDirection = false,
                orientation = Orientation.Horizontal,
                flingBehavior = fling,
            ),
    ) {
        SwipeBackground(
            direction = shown,
            armed = landing.value != RowSwipe.Settled,
            deleteLabel = deleteLabel,
            reviewLabel = reviewLabel,
            modifier = Modifier.matchParentSize(),
        )
        // The row is see-through; it slides over the action, so it needs the list's own surface.
        Box(
            Modifier
                .absoluteOffset { IntOffset(state.offset.let { if (it.isNaN()) 0 else it.roundToInt() }, 0) }
                .graphicsLayer { translationX = towardStart * peek.value }
                .background(MaterialTheme.colorScheme.surface),
        ) { content() }
    }
}

/**
 * A sideways drag that starts in the system's back-gesture band on either side of the screen
 * ([leftGuard] and [rightGuard] pixels of a [windowWidth]-wide window) doesn't reach the row: its
 * moves are taken before the row sees them, so the row stays put and the months don't page
 * either. Up-and-down scrolling from there is untouched. [rowLeft] is the row's left in the window.
 */
private fun Modifier.ignoreSwipesFromScreenEdges(
    leftGuard: Float,
    rightGuard: Float,
    windowWidth: Float,
    rowLeft: MutableFloatState,
): Modifier = if (leftGuard == 0f && rightGuard == 0f) {
    this
} else {
    onGloballyPositioned { rowLeft.floatValue = it.positionInWindow().x }
        .pointerInput(leftGuard, rightGuard, windowWidth) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!startsInEdgeGuard(rowLeft.floatValue + down.position.x, windowWidth, leftGuard, rightGuard)) {
                    return@awaitEachGesture
                }
                var sideways: Boolean? = null
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (sideways == null) {
                        val moved = change.position - down.position
                        if (moved.getDistance() > viewConfiguration.touchSlop) sideways = abs(moved.x) > abs(moved.y)
                    }
                    if (sideways == true) change.consume()
                }
            }
        }
}

/**
 * Opens the row [distance] toward Delete and closes it, once the list has settled. [onStart] runs
 * as it begins to move, so leaving the screen before then keeps the hint owed. With "Remove
 * animations" nothing moves and the hint stays owed; TalkBack offers both actions as custom
 * actions either way.
 */
private suspend fun peekOnce(peek: Animatable<Float, *>, distance: Float, onStart: () -> Unit) {
    val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
    if (scale <= 0f) return
    delay((HintMotion.DELAY_MILLIS * scale).toLong())
    onStart()
    peek.animateTo(distance, HintMotion.peek)
    delay((HintMotion.HOLD_MILLIS * scale).toLong())
    peek.animateTo(0f, HintMotion.peek)
}

/** The action under the sliding row: its color, its icon and its word, on the side it was pulled from. */
@Composable
private fun SwipeBackground(
    direction: RowSwipe,
    armed: Boolean,
    deleteLabel: String,
    reviewLabel: String,
    modifier: Modifier = Modifier,
) {
    if (direction == RowSwipe.Settled) return
    val dims = MaterialTheme.dims
    val isDelete = direction == RowSwipe.Delete
    val colors = MaterialTheme.colorScheme
    val container = if (isDelete) colors.errorContainer else colors.primaryContainer
    val onContainer = if (isDelete) colors.onErrorContainer else colors.onPrimaryContainer
    // The icon grows when letting go would act, so the threshold is seen as well as felt.
    val scale by animateFloatAsState(
        targetValue = if (armed) ARMED_ICON_SCALE else 1f,
        animationSpec = EffectsMotion.fadeOut,
        label = "swipeIconScale",
    )
    Row(
        modifier
            .background(container)
            .padding(horizontal = dims.spacing.l),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s, if (isDelete) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isDelete) Icons.Rounded.Delete else Icons.Rounded.DoneAll,
            contentDescription = null,
            tint = onContainer,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        )
        Text(
            if (isDelete) deleteLabel else reviewLabel,
            style = MaterialTheme.typography.labelLarge,
            color = onContainer,
        )
    }
}

/** The icon's size once letting go would act. */
private const val ARMED_ICON_SCALE = 1.2f
