package com.usesecuro.core.ui.state

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
 * What a list or screen shows when it has nothing: an optional [title], the [message], and an
 * optional action ("Add budget"). Centered; the caller's [modifier] sets its width and padding.
 */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        title?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        Text(
            message,
            style = if (title == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionText != null && onAction != null) {
            OutlinedButton(onClick = onAction) { Text(actionText) }
        }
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
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onRetry) { Text(stringResource(R.string.core_ui_retry)) }
    }
}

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
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun ErrorStatePreview() {
    val dims = MaterialTheme.dims
    SecuroTheme { Surface { ErrorState(message = "Couldn't reach the server.", onRetry = {}, modifier = Modifier.padding(dims.spacing.l)) } }
}
