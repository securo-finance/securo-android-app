package com.usesecuro.core.ui.profile

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.fab.FabAction

/** The agent button beside the bell: whether the agent is answering now, and answers not seen yet. */
@Immutable
data class AgentButtonState(
    val working: Boolean,
    val unreadCount: Int,
    val onClick: () -> Unit,
)

/**
 * Top bar action beside the bell: the agent's robot, opening the chat. While an answer is being
 * written (also one asked on the web) a ring turns around it, so it is plain the agent is at work
 * with the chat closed; finished answers not seen yet show as a count, like the bell's. Nothing when
 * the server has no agents. On wide windows it moves to the rail with the avatar ([inRail]).
 */
@Composable
fun AgentButton(modifier: Modifier = Modifier, inRail: Boolean = false) {
    val avatar = LocalProfileAvatar.current ?: return
    if (avatar.shownInRail != inRail) return
    val state = avatar.agentButton ?: return
    val count = state.unreadCount
    val description = when {
        state.working -> stringResource(R.string.core_ui_agent_working)
        count > 0 -> stringResource(R.string.core_ui_agent_unread, count)
        else -> stringResource(R.string.core_ui_agent)
    }
    IconButton(onClick = state.onClick, modifier = modifier.semantics { contentDescription = description }) {
        BadgedBox(
            badge = {
                if (count > 0 && !state.working) Badge { Text(if (count > MAX_BADGE_COUNT) "$MAX_BADGE_COUNT+" else count.toString()) }
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (state.working) WorkingRing()
                Icon(
                    Icons.Rounded.SmartToy,
                    contentDescription = null,
                    tint = if (state.working) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
            }
        }
    }
}

/**
 * The agent as an item of a section's FAB menu ([com.usesecuro.core.ui.fab.SectionFabMenu]): opens the
 * chat like [AgentButton]. Null when the server runs without agents, and on wide windows, where
 * the rail shows the agent.
 */
@Composable
fun agentFabAction(): FabAction? {
    val avatar = LocalProfileAvatar.current ?: return null
    // On wide windows (tablets) the rail already shows the agent ([AgentButton] with inRail).
    if (avatar.shownInRail) return null
    val state = avatar.agentButton ?: return null
    return FabAction(Icons.Rounded.SmartToy, stringResource(R.string.core_ui_agent), state.onClick)
}

/** A short arc turning around the robot; with animations off it stays still, still saying "at work". */
@Composable
private fun WorkingRing() {
    val dims = MaterialTheme.dims
    val primary = MaterialTheme.colorScheme.primary
    val track = primary.copy(alpha = TRACK_ALPHA)
    val turn by rememberInfiniteTransition(label = "agentRing").animateFloat(
        initialValue = 0f,
        targetValue = FULL_TURN,
        animationSpec = infiniteRepeatable(tween(TURN_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "agentRingTurn",
    )
    Box(
        Modifier
            .size(dims.avatar.small)
            .drawBehind {
                val stroke = dims.progress.stroke.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, FULL_TURN, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(primary, turn, ARC_SWEEP, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            },
    )
}

@PreviewLightDark
@Composable
private fun AgentButtonPreview() {
    SecuroTheme {
        CompositionLocalProvider(
            LocalProfileAvatar provides ProfileAvatarState(
                initials = "AS",
                agentButton = AgentButtonState(working = true, unreadCount = 0) {},
            ) {},
        ) {
            AgentButton()
        }
    }
}

@PreviewLightDark
@Composable
private fun AgentButtonUnreadPreview() {
    SecuroTheme {
        CompositionLocalProvider(
            LocalProfileAvatar provides ProfileAvatarState(
                initials = "AS",
                agentButton = AgentButtonState(working = false, unreadCount = PREVIEW_UNREAD) {},
            ) {},
        ) {
            AgentButton()
        }
    }
}

/** Larger counts show as "99+", like the bell. */
private const val MAX_BADGE_COUNT = 99
private const val PREVIEW_UNREAD = 2
private const val FULL_TURN = 360f
private const val ARC_SWEEP = 90f
private const val TURN_MILLIS = 1_100
private const val TRACK_ALPHA = 0.2f
