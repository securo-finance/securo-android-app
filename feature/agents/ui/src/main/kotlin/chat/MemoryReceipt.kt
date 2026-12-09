package com.usesecuro.feature.agents.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.MemoryChange
import com.usesecuro.feature.agents.repositoryapi.MemoryOp
import com.usesecuro.feature.agents.ui.R

/** How a memory receipt stands on this device: kept, being undone, or undone. */
internal enum class MemoryState { KEPT, UNDOING, UNDONE }

/**
 * What the agent wrote in its memory during this answer, as quiet lines under it (not a card: it
 * is a side note, not something to act on). Seeing it is what makes the memory trustworthy, and
 * Undo is the way out when it kept something it shouldn't have.
 */
@Composable
internal fun MemoryReceipt(
    card: AnswerCard.Memory,
    state: MemoryState,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        card.changes.forEach { change ->
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                Icon(
                    Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier.padding(top = dims.spacing.xxs).size(dims.icon.small),
                )
                Text(
                    memoryLine(change, struck = state == MemoryState.UNDONE),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (card.full) {
            Text(
                stringResource(R.string.feature_agents_ui_memory_full),
                style = MaterialTheme.typography.bodySmall,
                color = SecuroTheme.extendedColors.warning,
            )
        }
        if (card.changes.isNotEmpty()) {
            // Pulled back by the button's own inset, so its icon lines up with the lines' icons.
            val inset = ButtonDefaults.TextButtonWithIconContentPadding.calculateStartPadding(LocalLayoutDirection.current)
            AnimatedContent(state == MemoryState.UNDONE, Modifier.offset(x = -inset), label = "memoryUndo") { undone ->
                if (undone) {
                    // Where the button was and as tall, so nothing under it jumps when it turns.
                    Row(
                        Modifier
                            .heightIn(min = dims.layout.minTouchTarget)
                            .padding(ButtonDefaults.TextButtonWithIconContentPadding)
                            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = muted, modifier = Modifier.size(dims.icon.small))
                        Text(
                            stringResource(R.string.feature_agents_ui_memory_undone),
                            style = MaterialTheme.typography.labelLarge,
                            color = muted,
                        )
                    }
                } else {
                    TextButton(
                        onClick = onUndo,
                        enabled = state == MemoryState.KEPT,
                        contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(dims.icon.small))
                            Text(stringResource(R.string.feature_agents_ui_memory_undo))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun memoryLine(change: MemoryChange, struck: Boolean) = buildAnnotatedString {
    val prefix = stringResource(
        when (change.op) {
            MemoryOp.ADD -> R.string.feature_agents_ui_memory_add
            MemoryOp.UPDATE -> R.string.feature_agents_ui_memory_update
            MemoryOp.REMOVE -> R.string.feature_agents_ui_memory_remove
        },
    )
    val tags = buildList {
        if (change.forEveryone) add(stringResource(R.string.feature_agents_ui_memory_everyone))
        if (change.agentOnly) add(stringResource(R.string.feature_agents_ui_memory_this_agent))
    }
    withStyle(SpanStyle(textDecoration = if (struck) TextDecoration.LineThrough else null)) {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(prefix) }
        append(' ')
        append(change.shown)
    }
    tags.forEach { append(" · $it") }
}

internal val MemoryNotice.messageRes: Int
    get() = when (this) {
        MemoryNotice.CHANGED_SINCE -> R.string.feature_agents_ui_memory_changed_since
        MemoryNotice.FAILED -> R.string.feature_agents_ui_memory_undo_failed
    }
