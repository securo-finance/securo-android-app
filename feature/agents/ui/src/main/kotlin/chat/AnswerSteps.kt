package com.usesecuro.feature.agents.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.AVATAR_ICON_RATIO
import com.usesecuro.core.designsystem.theme.INACTIVE_ALPHA
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.StepOutcome
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import com.usesecuro.feature.agents.ui.R
import com.usesecuro.core.designsystem.R as DesignR

/**
 * Who is answering: the Securo mark in a small circle and the agent's name, above each answer, so a
 * long conversation reads as a dialogue and the answer is clearly the agent's, not the app's.
 */
@Composable
internal fun AnswerHeader(name: String?, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Row(
        modifier.semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        AgentMark(Modifier.size(dims.avatar.tiny))
        if (!name.isNullOrBlank()) {
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The Securo mark on a tinted circle: the agent's face in the chat. */
@Composable
internal fun AgentMark(modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(DesignR.drawable.core_designsystem_securo_logo),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth(AVATAR_ICON_RATIO).aspectRatio(MARK_ASPECT),
        )
    }
}

/**
 * What the agent is doing now, in the person's words ("Checking your budgets…"), never a tool's
 * name. A dot breathes while it works, and the words cross-fade as the activity changes, so a
 * new step reads as progress rather than a flicker. Read out politely by screen readers.
 */
@Composable
internal fun WorkingLine(activity: RunActivity, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val pulse by rememberInfiniteTransition(label = "agentWorking").animateFloat(
        initialValue = PULSE_MIN_ALPHA,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
        label = "agentWorkingPulse",
    )
    Row(
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        // The header above already says who: a small dot breathes here instead of a second mark.
        Box(Modifier.size(dims.spacing.s).alpha(pulse).background(MaterialTheme.colorScheme.primary, CircleShape))
        AnimatedContent(
            targetState = activity.label(),
            transitionSpec = { fadeIn(tween(FADE_MILLIS)) togetherWith fadeOut(tween(FADE_MILLIS)) },
            label = "agentWorkingLabel",
        ) { label ->
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun RunActivity.label(): Int = when (this) {
    RunActivity.Thinking -> R.string.feature_agents_ui_thinking
    RunActivity.Writing -> R.string.feature_agents_ui_writing
    is RunActivity.Tool -> ToolActivity.of(name).working
}

/**
 * What the agent looked at for an answer, quiet by default: one line naming what it consulted
 * ("Budgets · Transactions") with a check, or a warning when a step failed. A tap opens each step
 * with what it found, for anyone who wants to check the agent's work; nothing technical shows.
 */
@Composable
internal fun AnswerSteps(steps: List<ToolStep>, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable { mutableStateOf(false) }
    val activities = remember(steps) { steps.map { ToolActivity.of(it.name) }.distinct() }
    val failed = steps.any { it.outcome == StepOutcome.FAILED }
    val summary = activities.map { stringResource(it.noun) }.joinToString(SEPARATOR)
    val turn by animateFloatAsState(if (open) HALF_TURN else 0f, label = "agentStepsChevron")
    Column(modifier.animateContentSize()) {
        Row(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(if (open) R.string.feature_agents_ui_steps_hide else R.string.feature_agents_ui_steps_show),
                ) { open = !open }
                .minimumInteractiveComponentSize()
                .padding(end = dims.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            Icon(
                if (failed) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = if (failed) stringResource(R.string.feature_agents_ui_step_failed) else null,
                tint = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(dims.icon.small),
            )
            Text(
                summary,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(dims.icon.small).rotate(turn),
            )
        }
        AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            StepList(steps)
        }
    }
}

@Composable
private fun StepList(steps: List<ToolStep>) {
    val dims = MaterialTheme.dims
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(vertical = dims.spacing.xs)) {
            steps.forEach { StepRow(it) }
        }
    }
}

@Composable
private fun StepRow(step: ToolStep) {
    val dims = MaterialTheme.dims
    val activity = ToolActivity.of(step.name)
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = dims.spacing.m, vertical = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Icon(activity.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(dims.icon.medium))
        Text(stringResource(activity.noun), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        when (step.outcome) {
            StepOutcome.FAILED -> Text(
                stringResource(R.string.feature_agents_ui_step_failed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
            StepOutcome.DONE -> step.count?.let {
                Text(
                    stringResource(R.string.feature_agents_ui_step_results, it),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StepOutcome.RUNNING -> RunningDot()
        }
    }
}

@Composable
private fun RunningDot() {
    val pulse by rememberInfiniteTransition(label = "agentStepRunning").animateFloat(
        initialValue = PULSE_MIN_ALPHA,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
        label = "agentStepRunningPulse",
    )
    Box(Modifier.size(MaterialTheme.dims.spacing.s).alpha(pulse).background(MaterialTheme.colorScheme.primary, CircleShape))
}

/**
 * The passages the agent read in the person's documents to answer, shown as quotes under the
 * answer: the person sees what the answer stands on and can judge it. Each opens to its full text.
 */
@Composable
internal fun AnswerSources(excerpts: List<String>, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Row(
            Modifier.semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(dims.icon.small),
            )
            Text(
                stringResource(R.string.feature_agents_ui_sources_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        excerpts.forEach { Excerpt(it) }
    }
}

@Composable
private fun Excerpt(text: String) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable(text) { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(if (open) R.string.feature_agents_ui_excerpt_less else R.string.feature_agents_ui_excerpt_more),
                ) { open = !open }
                .height(IntrinsicSize.Min)
                .padding(dims.spacing.m),
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            // A quote's bar, at the start side: it mirrors in right-to-left languages.
            Box(
                Modifier
                    .width(dims.spacing.xxsPlus)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = INACTIVE_ALPHA), CircleShape),
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (open) Int.MAX_VALUE else EXCERPT_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).animateContentSize(),
            )
        }
    }
}

private const val SEPARATOR = " · "
private const val HALF_TURN = 180f
private const val PULSE_MIN_ALPHA = 0.3f
private const val PULSE_MILLIS = 700
private const val FADE_MILLIS = 220
private const val EXCERPT_LINES = 3

/** The Securo mark's width over its height. */
private const val MARK_ASPECT = 58f / 44f
