package com.usesecuro.feature.agents.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.ChatAttachment
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.ui.R
import com.usesecuro.feature.agents.ui.chat.attach.SentFiles

@Composable
internal fun MessageBubble(
    message: ChatMessage,
    proposals: ProposalsUi,
    onCard: (AgentChatAction) -> Unit,
    thumbnails: Map<String, ImageBitmap>,
    modifier: Modifier = Modifier,
) {
    when (message.role) {
        ChatRole.USER -> QuestionBubble(message.text, message.attachments, thumbnails, modifier)
        ChatRole.AGENT -> Answer(message.text, message.tools, message.cards, proposals, onCard, modifier)
    }
}

/**
 * The person's question: a bubble at the end side, hugging its text up to four fifths of the width.
 * The files it carried sit just above it, at the same side: photos as pictures, PDFs by name.
 */
@Composable
private fun QuestionBubble(
    text: String,
    files: List<ChatAttachment>,
    thumbnails: Map<String, ImageBitmap>,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val corner = dims.corner.bubble
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        if (files.isNotEmpty()) SentFiles(files, thumbnails)
        if (text.isNotBlank()) QuestionText(text, corner)
    }
}

@Composable
private fun QuestionText(text: String, corner: Dp) {
    val dims = MaterialTheme.dims
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Spacer(Modifier.weight(1f - QUESTION_WIDTH))
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            // The corner by the edge is tighter: the bubble points to who said it.
            shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomEnd = dims.corner.extraSmall, bottomStart = corner),
            modifier = Modifier.weight(QUESTION_WIDTH, fill = false),
        ) {
            SelectionContainer {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
                )
            }
        }
    }
}

/** The agent's answer: its text across the width, selectable, the tools it looked at, and what it proposes. */
@Composable
private fun Answer(
    text: String,
    tools: List<String>,
    cards: List<AnswerCard>,
    proposals: ProposalsUi,
    onCard: (AgentChatAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        val shownTools = tools.visibleTools()
        if (shownTools.isNotEmpty()) ToolsUsed(shownTools)
        if (text.isNotBlank()) SelectionContainer { AgentMarkdown(text) }
        cards.forEach { AnswerCardView(it, proposals, onCard) }
    }
}

/** The answer being written: what came so far, and a line saying what the agent is doing now. */
@Composable
internal fun StreamingBubble(
    answer: StreamingAnswer,
    proposals: ProposalsUi,
    onCard: (AgentChatAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        val shownTools = answer.tools.visibleTools()
        if (shownTools.isNotEmpty()) ToolsUsed(shownTools)
        if (answer.text.isNotBlank()) AgentMarkdown(answer.text)
        // A proposal can be applied while the agent is still writing: it is ready once it shows.
        answer.cards.forEach { AnswerCardView(it, proposals, onCard) }
        WorkingLine(answer.activity)
    }
}

@Composable
private fun WorkingLine(activity: RunActivity) {
    val dims = MaterialTheme.dims
    val label = when (activity) {
        RunActivity.Thinking -> stringResource(R.string.feature_agents_ui_thinking)
        RunActivity.Writing -> stringResource(R.string.feature_agents_ui_writing)
        is RunActivity.Tool -> stringResource(R.string.feature_agents_ui_using_tool, activity.name.toolLabel())
    }
    val pulse by rememberInfiniteTransition(label = "agentWorking").animateFloat(
        initialValue = PULSE_MIN_ALPHA,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS), RepeatMode.Reverse),
        label = "agentWorkingPulse",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Box(
            Modifier
                .size(dims.spacing.s)
                .alpha(pulse)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What the agent looked at for this answer ("Used: list transactions, budgets"). */
@Composable
private fun ToolsUsed(tools: List<String>) {
    val dims = MaterialTheme.dims
    val names = remember(tools) { tools.distinct().joinToString(", ") { it.toolLabel() } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Icon(
            Icons.Rounded.Build,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(dims.icon.extraSmall),
        )
        Text(
            stringResource(R.string.feature_agents_ui_tools_used, names),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The tools listed above an answer: saving to memory shows as its own receipt instead, as on the web. */
private fun List<String>.visibleTools(): List<String> = filterNot { it == MEMORY_TOOL }

/** A tool's name as words: `list_transactions` reads "list transactions". */
internal fun String.toolLabel(): String = replace('_', ' ').replace('.', ' ').trim()

/** An answer's Markdown as the chat shows it. */
@Composable
internal fun AgentMarkdown(text: String, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val blocks = remember(text) { parseMarkdown(text) }
    val styles = remember(colors) {
        InlineStyles(
            code = SpanStyle(fontFamily = FontFamily.Monospace, background = colors.surfaceContainerHighest),
            link = SpanStyle(color = colors.primary, textDecoration = TextDecoration.Underline),
        )
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Paragraph -> Text(inlineMarkdown(block.text, styles), style = typography.bodyLarge)
                is MarkdownBlock.Heading -> Text(
                    inlineMarkdown(block.text, styles),
                    style = if (block.level <= 2) typography.titleMedium else typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                is MarkdownBlock.ListItem -> Row(Modifier.padding(start = dims.spacing.l * block.depth)) {
                    Text(block.marker, style = typography.bodyLarge, modifier = Modifier.widthIn(min = dims.spacing.lPlus))
                    Text(inlineMarkdown(block.text, styles), style = typography.bodyLarge)
                }
                is MarkdownBlock.Code -> CodeBlock(block.text)
                is MarkdownBlock.Chart -> AgentChartBlock(block.json) { CodeBlock(it) }
                MarkdownBlock.ChartPending -> ChartPlaceholder()
                is MarkdownBlock.Table -> MarkdownTable(block, styles)
                MarkdownBlock.Rule -> HorizontalDivider(Modifier.padding(vertical = dims.spacing.xs))
            }
        }
    }
}

/** Code keeps its lines: it scrolls sideways instead of wrapping. */
@Composable
private fun CodeBlock(text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.merge(TextStyle(fontFamily = FontFamily.Monospace)),
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(MaterialTheme.dims.spacing.m),
        )
    }
}

/** A table scrolls sideways when it is wider than the screen, so no column gets squeezed. */
@Composable
private fun MarkdownTable(table: MarkdownBlock.Table, styles: InlineStyles) {
    val dims = MaterialTheme.dims
    val typography = MaterialTheme.typography
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(dims.spacing.m), horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
            table.header.indices.forEach { column ->
                Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                    Text(inlineMarkdown(table.header[column], styles), style = typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    table.rows.forEach { row -> Text(inlineMarkdown(row[column], styles), style = typography.bodyMedium) }
                }
            }
        }
    }
}

private const val QUESTION_WIDTH = 0.8f
private const val PULSE_MIN_ALPHA = 0.3f
private const val PULSE_MILLIS = 700

private const val MEMORY_TOOL = "remember"
