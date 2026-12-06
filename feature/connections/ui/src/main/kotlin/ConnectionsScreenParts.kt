package com.usesecuro.feature.connections.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One connection: its name, provider, status and last sync, with Sync or Reconnect and Disconnect.
 * Tapping it opens its settings.
 */
@Composable
internal fun ConnectionCard(
    connection: BankConnection,
    provider: BankProvider?,
    canWrite: Boolean,
    isBusy: Boolean,
    actionsEnabled: Boolean,
    onSync: () -> Unit,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale) }
    // Tapping it opens its settings (read only for viewers).
    Card(
        onClick = onOpenSettings,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                Text(
                    connectionName(connection, provider),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(statusText(connection.status), statusColor(connection.status))
            }
            val synced = connection.lastSyncAt?.let {
                stringResource(R.string.feature_connections_ui_last_sync, formatter.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())))
            } ?: stringResource(R.string.feature_connections_ui_never_synced)
            Text(
                listOfNotNull(provider?.displayName ?: connection.provider, synced).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (canWrite) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (isBusy) {
                        CircularProgressIndicator(Modifier.padding(dims.spacing.s).size(dims.progress.medium), strokeWidth = dims.progress.stroke)
                    }
                    TextButton(onClick = onDisconnect, enabled = actionsEnabled) {
                        Text(stringResource(R.string.feature_connections_ui_disconnect), color = MaterialTheme.colorScheme.error)
                    }
                    if (connection.status.needsReconnect) {
                        TextButton(onClick = onReconnect, enabled = actionsEnabled) { Text(stringResource(R.string.feature_connections_ui_reconnect)) }
                    }
                    // A failing connection can still be retried as it is, like the web offers.
                    if (!connection.status.needsReconnect || connection.status == ConnectionStatus.ERROR) {
                        TextButton(onClick = onSync, enabled = actionsEnabled) { Text(stringResource(R.string.feature_connections_ui_sync)) }
                    }
                }
            }
        }
    }
}
