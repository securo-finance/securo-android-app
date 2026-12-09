package com.usesecuro.feature.accounts.ui.list

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.color.readableOn
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.feature.accounts.ui.R

/**
 * A bank section's heading with how its connection is doing right under it: "Synced 2 hours ago"
 * in quiet gray, or "Reconnect to keep syncing" in amber with a Reconnect button that opens Bank
 * connections. Freshness sits next to the balances it qualifies, so a figure that stopped
 * updating is never mistaken for a current one.
 */
@Composable
internal fun InstitutionHeading(
    title: String,
    health: ConnectionHealth?,
    onOpenConnections: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** On a phone the button sits at the end, under the thumb; across a wide grid it stays beside the text it acts on. */
    buttonAtEnd: Boolean = true,
    now: Long = System.currentTimeMillis(),
) {
    val dims = MaterialTheme.dims
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
        Column(if (buttonAtEnd) Modifier.weight(1f) else Modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            SectionHeading(title)
            when (health) {
                null -> Unit
                is ConnectionHealth.Synced -> Text(
                    text = health.lastSyncAt?.let { stringResource(R.string.feature_accounts_ui_synced_ago, relativeTime(it, now)) }
                        ?: stringResource(R.string.feature_accounts_ui_never_synced),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ConnectionHealth.NeedsReconnect -> BrokenLine()
            }
        }
        if (health == ConnectionHealth.NeedsReconnect && onOpenConnections != null) {
            TextButton(onClick = onOpenConnections) { Text(stringResource(R.string.feature_accounts_ui_reconnect)) }
        }
    }
}

@Composable
private fun BrokenLine() {
    val dims = MaterialTheme.dims
    val warning = SecuroTheme.extendedColors.warning
    // Amber straight on the background is too faint for small text: deepened (or lifted on dark) to 4.5:1.
    val background = MaterialTheme.colorScheme.background
    val text = readableOn(warning, background, background, MIN_TEXT_CONTRAST)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = text, modifier = Modifier.size(dims.icon.small))
        Text(
            text = stringResource(R.string.feature_accounts_ui_reconnect_needed),
            style = MaterialTheme.typography.bodySmall,
            color = text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "2 hours ago" in the app's language; anything under a minute reads as one minute, never "0 minutes". */
private fun relativeTime(at: Long, now: Long): String =
    DateUtils.getRelativeTimeSpanString(
        at.coerceAtMost(now - DateUtils.MINUTE_IN_MILLIS),
        now,
        DateUtils.MINUTE_IN_MILLIS,
    ).toString()

private const val MIN_TEXT_CONTRAST = 4.5f
