package com.usesecuro.feature.transactions.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.theme.HintMotion
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.theme.EffectsMotion
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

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
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { it * SWIPE_THRESHOLD_FRACTION })
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state) {
        snapshotFlow { state.targetValue != SwipeToDismissBoxValue.Settled }
            .distinctUntilChanged()
            .drop(1)
            .collect { armed -> if (armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    }
    LaunchedEffect(state) {
        // The list saves each row's swipe by its key, so a row brought back by Undo returns swiped
        // away: it comes back at rest, and only a swipe made from here on acts.
        if (state.currentValue != SwipeToDismissBoxValue.Settled) state.snapTo(SwipeToDismissBoxValue.Settled)
        snapshotFlow { state.currentValue }.drop(1).collect { value ->
            when (value) {
                // The row leaves the list; Undo brings it back as it was.
                SwipeToDismissBoxValue.EndToStart -> currentActions?.onDelete(current)
                // Reviewing keeps the row: it springs back first, then loses its "New" badge.
                // In that order, since the row shrinking mid-way would stop it half open.
                SwipeToDismissBoxValue.StartToEnd -> scope.launch {
                    try {
                        state.reset()
                    } finally {
                        currentActions?.onMarkReviewed(current)
                    }
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        }
    }
    // The one-time hint: the row opens part way toward Delete and closes, so the gesture is found.
    val peek = remember { Animatable(0f) }
    val peekDistance = with(LocalDensity.current) { MaterialTheme.dims.let { it.spacing.huge + it.spacing.xxl }.toPx() }
    val towardStart = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -1f else 1f
    val atRest = state.dismissDirection == SwipeToDismissBoxValue.Settled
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
    val deleteLabel = stringResource(R.string.feature_transactions_ui_delete)
    val reviewLabel = stringResource(R.string.feature_transactions_ui_mark_reviewed)
    SwipeToDismissBox(
        state = state,
        modifier = modifier.semantics {
            customActions = listOfNotNull(
                CustomAccessibilityAction(reviewLabel) { actions?.onMarkReviewed(current); true }.takeIf { review },
                CustomAccessibilityAction(deleteLabel) { actions?.onDelete(current); true }.takeIf { delete },
            )
        },
        enableDismissFromStartToEnd = review,
        enableDismissFromEndToStart = delete,
        backgroundContent = {
            SwipeBackground(
                direction = if (peek.value != 0f) SwipeToDismissBoxValue.EndToStart else state.dismissDirection,
                armed = state.targetValue != SwipeToDismissBoxValue.Settled,
                deleteLabel = deleteLabel,
                reviewLabel = reviewLabel,
            )
        },
    ) {
        // The row is see-through; it slides over the action, so it needs the list's own surface.
        Box(
            Modifier
                .graphicsLayer { translationX = towardStart * peek.value }
                .background(MaterialTheme.colorScheme.surface),
        ) { content() }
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
    direction: SwipeToDismissBoxValue,
    armed: Boolean,
    deleteLabel: String,
    reviewLabel: String,
) {
    if (direction == SwipeToDismissBoxValue.Settled) return
    val dims = MaterialTheme.dims
    val isDelete = direction == SwipeToDismissBoxValue.EndToStart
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
        Modifier
            .fillMaxSize()
            .background(container)
            .padding(horizontal = dims.spacing.l),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s, if (isDelete) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isDelete) Icons.Rounded.DeleteOutline else Icons.Rounded.DoneAll,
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

/** How far across the row a swipe must go before letting go acts: far enough that a scroll can't. */
private const val SWIPE_THRESHOLD_FRACTION = 0.4f

/** The icon's size once letting go would act. */
private const val ARMED_ICON_SCALE = 1.2f
