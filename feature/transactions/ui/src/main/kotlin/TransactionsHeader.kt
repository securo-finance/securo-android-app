package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.designsystem.component.listColumns
import com.usesecuro.core.designsystem.component.listSidePadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.transition.SELECTION_TRANSITION_MILLIS

/**
 * The list's header: [content] (the month strip over the filter chips). While [selecting], a
 * "Select all" row cross-fades into the same space, so nothing below moves; the header underneath
 * is hidden from touch and TalkBack meanwhile.
 */
@Composable
internal fun TransactionsHeader(
    selecting: Boolean,
    allState: ToggleableState,
    onToggleAll: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val selectAllShown by animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = tween(SELECTION_TRANSITION_MILLIS),
        label = "selectAll",
    )
    Box(modifier) {
        Column(
            Modifier
                .graphicsLayer { alpha = 1f - selectAllShown }
                .then(if (selecting) Modifier.clearAndSetSemantics { } else Modifier),
        ) { content() }
        if (selecting || selectAllShown > 0f) {
            BoxWithConstraints(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = selectAllShown },
                contentAlignment = Alignment.CenterStart,
            ) {
                // The list's own side padding (centered on wide windows), so the checkbox lines up
                // with the rows' checkboxes below it.
                val dims = MaterialTheme.dims
                val side = dims.listSidePadding(maxWidth, dims.listColumns(maxWidth))
                // Under the row, over the hidden strip and chips: touches meant for them stop here
                // (the top-most sibling hit takes a touch), while the row above still gets its own.
                if (selecting) Box(Modifier.matchParentSize().blockTouches())
                SelectAllRow(
                    allState,
                    onToggleAll,
                    enabled = selecting,
                    modifier = Modifier.padding(horizontal = side),
                )
            }
        }
    }
}

/** "Select all", its checkbox lined up with the rows' checkboxes (in an avatar-sized box). */
@Composable
private fun SelectAllRow(
    state: ToggleableState,
    onToggle: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Row(
        modifier
            .fillMaxWidth()
            .triStateToggleable(
                state = state,
                enabled = enabled,
                role = Role.Checkbox,
                onClick = onToggle
            )
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Box(Modifier.size(dims.avatar.medium), contentAlignment = Alignment.Center) {
            TriStateCheckbox(state = state, onClick = null)
        }
        Text(
            stringResource(R.string.feature_transactions_ui_bulk_select_all),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** Takes every touch that lands on it, so the content under it sees none. */
private fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent().changes.forEach { it.consume() }
        }
    }
}
