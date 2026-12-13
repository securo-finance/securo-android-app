package com.usesecuro.core.ui.state

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.INDICATOR_TINT_ALPHA
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/**
 * What a list or screen shows when it has nothing: an optional [icon], an optional [title], the
 * [message], and an optional action ("Add budget"). Centered; the caller's [modifier] sets its
 * width and padding.
 *
 * A [secondaryActionText] is a second way to fill the list that is just as valid ("Connect a bank"
 * and "Add account"): both are outlined buttons of equal weight, side by side, stacking when they
 * don't fit on one line.
 *
 * [icon] is the section's own glyph (the one in the menu or bar that led here), drawn in the
 * workspace color on the same tint as the selected section's pill. Only for a list that has nothing
 * *yet*: "nothing matches" and errors stay text, and the green check stays for real end points.
 */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    icon: Painter? = null,
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        icon?.let { EmptyStateIcon(it) }
        title?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        Text(
            message,
            style = if (title == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        val actions = listOfNotNull(
            onAction?.let { action -> actionText?.let { it to action } },
            onSecondaryAction?.let { action -> secondaryActionText?.let { it to action } },
        )
        if (actions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
            ) {
                actions.forEach { (text, onClick) -> OutlinedButton(onClick = onClick) { Text(text) } }
            }
        }
    }
}

/** The section's glyph on a round workspace-color tint, a step above an empty state's title. Decorative. */
@Composable
fun EmptyStateIcon(icon: Painter, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val color = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .padding(bottom = dims.spacing.s)
            .size(dims.avatar.huge)
            .background(color.copy(alpha = INDICATOR_TINT_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(dims.icon.large))
    }
}

/**
 * What a list, card or screen shows when loading failed: the [message] and "Retry". Centered by
 * default; [alignment] = `Start` inside a card's text column.
 */
@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    val dims = MaterialTheme.dims
    Column(modifier, horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // A message over two lines stays centered under itself, like an empty state's.
            textAlign = if (alignment == Alignment.CenterHorizontally) TextAlign.Center else TextAlign.Start,
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.core_ui_retry)) }
    }
}

/**
 * For an empty or error state that is all a screen (or the space under its controls) shows: it
 * fills that space and sits in its middle, both ways, on every window size. A list's own message
 * uses `emptyStateItem` instead; a message among other content stays where it is.
 */
fun Modifier.centeredState(): Modifier = fillMaxSize().wrapContentSize(Alignment.Center)

@PreviewLightDark
@Composable
private fun EmptyStatePreview() {
    val dims = MaterialTheme.dims
    SecuroTheme {
        Surface {
            EmptyState(
                message = "Add a budget to follow your spending by category.",
                title = "No budgets this month",
                actionText = "Add budget",
                onAction = {},
                icon = painterResource(SecuroIcons.Budgets),
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
    }
}

/** Two equal ways to fill the list. */
@PreviewLightDark
@Composable
private fun EmptyStateTwoActionsPreview() {
    val dims = MaterialTheme.dims
    SecuroTheme {
        Surface {
            EmptyState(
                message = "Add the accounts you want to track, like a checking account, a card or a wallet.",
                title = "No accounts yet",
                actionText = "Connect a bank",
                onAction = {},
                secondaryActionText = "Add account",
                onSecondaryAction = {},
                icon = painterResource(SecuroIcons.Accounts),
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun EmptyStateIconPreview() {
    SecuroTheme { Surface { EmptyStateIcon(painterResource(SecuroIcons.Transactions)) } }
}

@PreviewLightDark
@Composable
private fun ErrorStatePreview() {
    val dims = MaterialTheme.dims
    SecuroTheme { Surface { ErrorState(message = "Couldn't reach the server.", onRetry = {}, modifier = Modifier.padding(dims.spacing.l)) } }
}
