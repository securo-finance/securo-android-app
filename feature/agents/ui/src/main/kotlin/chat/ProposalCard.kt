package com.usesecuro.feature.agents.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.TintedAvatar
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.ProposalSummary
import com.usesecuro.feature.agents.ui.R

/** How a proposal stands on this device: waiting for the person, being applied, done, or out of date. */
internal enum class ProposalState { PENDING, APPLYING, APPLIED, STALE }

/** A card under the agent's answer: a change to apply with one tap, or why the agent couldn't propose it. */
@Composable
internal fun AnswerCardView(
    card: AnswerCard,
    proposals: ProposalsUi,
    onCard: (AgentChatAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (card) {
        is AnswerCard.Proposal -> ProposalCard(
            proposal = card.proposal,
            state = proposals.stateOf(card.proposal.key),
            stale = proposals.stale[card.proposal.key],
            onApply = { onCard(AgentChatAction.ApplyProposal(card.proposal)) },
            modifier = modifier,
        )
        is AnswerCard.ProposalError -> ProposalErrorCard(card.message, modifier)
        is AnswerCard.Memory -> MemoryReceipt(
            card = card,
            state = proposals.memoryStateOf(card.key),
            onUndo = { onCard(AgentChatAction.UndoMemory(card)) },
            modifier = modifier,
        )
    }
}

/**
 * A change the agent prepared. Nothing happens until Apply: the card says what changes in the
 * web's words, and once applied it stays as a receipt with a check instead of the button.
 */
@Composable
internal fun ProposalCard(
    proposal: AgentProposal,
    state: ProposalState,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
    stale: ProposalOutcome.Stale? = null,
) {
    val dims = MaterialTheme.dims
    val haptics = LocalHapticFeedback.current
    val takenBy = proposal.summary.takenBy()
    val (icon, tint) = when (state) {
        ProposalState.APPLIED -> Icons.Rounded.CheckCircle to SecuroTheme.extendedColors.income
        ProposalState.STALE -> Icons.Rounded.WarningAmber to SecuroTheme.extendedColors.warning
        ProposalState.PENDING, ProposalState.APPLYING -> Icons.Rounded.AutoAwesome to MaterialTheme.colorScheme.primary
    }
    val overline = when (state) {
        ProposalState.APPLIED -> stringResource(R.string.feature_agents_ui_proposal_applied)
        ProposalState.STALE -> stringResource(R.string.feature_agents_ui_proposal_stale)
        ProposalState.PENDING, ProposalState.APPLYING -> stringResource(R.string.feature_agents_ui_proposal_label)
    }
    SecuroCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(dims.spacing.l),
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            CardIcon(icon, tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                Text(
                    overline.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state == ProposalState.PENDING || state == ProposalState.APPLYING) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        tint
                    },
                )
                Text(
                    stringResource(proposal.kind.titleRes()),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    proposalSummary(proposal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (takenBy != null) {
                    Text(
                        stringResource(R.string.feature_agents_ui_proposal_collision, takenBy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (stale != null) {
                    Text(
                        if (stale.updated > 0) {
                            stringResource(R.string.feature_agents_ui_proposal_stale_targets_partial, stale.updated, stale.missing)
                        } else {
                            stringResource(R.string.feature_agents_ui_proposal_stale_targets, stale.missing)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AnimatedContent(state == ProposalState.PENDING || state == ProposalState.APPLYING, label = "proposalApply") { open ->
                    if (open) {
                        FilledTonalButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                onApply()
                            },
                            // A name already in use would be refused: the web greys it out too.
                            enabled = state == ProposalState.PENDING && takenBy == null,
                            shape = CircleShape,
                            modifier = Modifier.padding(top = dims.spacing.s),
                        ) {
                            Text(stringResource(R.string.feature_agents_ui_proposal_apply))
                        }
                    }
                }
            }
        }
    }
}

/** The agent tried to propose something the server refused to build: its reason, as the server said it. */
@Composable
internal fun ProposalErrorCard(message: String, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(dims.spacing.l),
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardIcon(Icons.Rounded.ErrorOutline, MaterialTheme.colorScheme.error)
            // As on the web: the server's reason alone, which the agent reads too and usually fixes.
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CardIcon(icon: ImageVector, tint: Color) {
    TintedAvatar(icon, tint, size = MaterialTheme.dims.avatar.small)
}

/**
 * The cards of the conversation as this device knows them: which proposals were applied or are on
 * their way, and which memory receipts were undone.
 */
@Immutable
internal data class ProposalsUi(
    val applied: Set<String> = emptySet(),
    val applying: Set<String> = emptySet(),
    val stale: Map<String, ProposalOutcome.Stale> = emptyMap(),
    val undone: Set<String> = emptySet(),
    val undoing: Set<String> = emptySet(),
) {
    fun memoryStateOf(key: String): MemoryState = when (key) {
        in undone -> MemoryState.UNDONE
        in undoing -> MemoryState.UNDOING
        else -> MemoryState.KEPT
    }

    fun stateOf(key: String): ProposalState = when (key) {
        in applied -> ProposalState.APPLIED
        in stale -> ProposalState.STALE
        in applying -> ProposalState.APPLYING
        else -> ProposalState.PENDING
    }
}

/** The name the proposal would create when it is already used, which the server would refuse. */
private fun ProposalSummary.takenBy(): String? = when (this) {
    is ProposalSummary.Named -> takenBy
    is ProposalSummary.NewAccount -> takenBy
    is ProposalSummary.AccountChanges -> takenBy
    is ProposalSummary.NewAsset -> takenBy
    else -> null
}
