package com.usesecuro.feature.settings.ui.security

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.format.isolate
import com.usesecuro.core.ui.format.readAs
import com.usesecuro.core.ui.format.spokenArrows
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.settings.repositoryapi.AccessLogAction
import com.usesecuro.feature.settings.repositoryapi.AccessLogEntry
import com.usesecuro.feature.settings.ui.R
import com.usesecuro.feature.settings.ui.messageRes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun AccountSecurityRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountSecurityViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AccountSecurityScreen(
        uiState = uiState,
        actions = AccountSecurityActions(
            onAccept = viewModel::accept,
            onDecline = viewModel::decline,
            onRetry = viewModel::load,
            onRetryLog = viewModel::retryLog,
            onLoadMore = viewModel::loadMore,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

internal data class AccountSecurityActions(
    val onAccept: () -> Unit = {},
    val onDecline: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRetryLog: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

@Composable
internal fun AccountSecurityScreen(
    uiState: AccountSecurityUiState,
    actions: AccountSecurityActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    val message = uiState.message?.let { messageText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            actions.onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(R.string.feature_settings_ui_security_title), onBack = onBack) },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.isLoading -> ShimmerLines(Modifier.padding(dims.spacing.l))
                uiState.loadError != null -> ErrorState(
                    message = stringResource(uiState.loadError.messageRes),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )

                else -> SecurityContent(uiState, actions)
            }
        }
    }
}

@Composable
private fun SecurityContent(uiState: AccountSecurityUiState, actions: AccountSecurityActions) {
    val dims = MaterialTheme.dims
    LazyColumn(Modifier.contentWidth().fillMaxSize()) {
        uiState.pendingEmail?.let { pending ->
            item(key = "email-change") {
                EmailChangeCard(
                    pendingEmail = pending,
                    isAnswering = uiState.isAnswering,
                    onAccept = actions.onAccept,
                    onDecline = actions.onDecline,
                    modifier = Modifier.padding(dims.spacing.l),
                )
            }
        }
        item(key = "log-heading") {
            Column(
                Modifier.padding(start = dims.spacing.l, end = dims.spacing.l, top = dims.spacing.l, bottom = dims.spacing.s),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
            ) {
                Text(stringResource(R.string.feature_settings_ui_access_log_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.feature_settings_ui_access_log_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val entries = uiState.entries
        items(count = entries.size, key = { entries[it].id }) { index ->
            AccessLogRow(entries[index], myEmail = uiState.email)
            HorizontalDivider(Modifier.padding(horizontal = dims.spacing.l))
        }
        item(key = "log-end") { LogEnd(uiState, actions) }
    }
}

/** Below the entries: why there are none, the error, or the next page. */
@Composable
private fun LogEnd(uiState: AccountSecurityUiState, actions: AccountSecurityActions) {
    val dims = MaterialTheme.dims
    val note = when {
        !uiState.logSupported -> R.string.feature_settings_ui_access_log_unsupported
        uiState.logError == null && uiState.entries.isEmpty() -> R.string.feature_settings_ui_access_log_empty
        else -> null
    }
    Box(Modifier.fillMaxWidth().padding(dims.spacing.l), contentAlignment = Alignment.Center) {
        when {
            note != null -> Text(
                stringResource(note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            uiState.logError != null -> ErrorState(
                message = stringResource(R.string.feature_settings_ui_access_log_error),
                onRetry = actions.onRetryLog,
            )

            uiState.isLoadingMore -> ShimmerLines(Modifier.fillMaxWidth())
            uiState.canLoadMore -> TextButton(onClick = actions.onLoadMore) {
                Text(stringResource(R.string.feature_settings_ui_access_log_load_more))
            }
        }
    }
}

/** An administrator asked to move the account to [pendingEmail]: nothing changes until the user says so. */
@Composable
private fun EmailChangeCard(
    pendingEmail: String,
    isAnswering: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            Text(stringResource(R.string.feature_settings_ui_email_change_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.feature_settings_ui_email_change_description, pendingEmail),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onAccept, enabled = !isAnswering, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_settings_ui_email_change_accept))
            }
            OutlinedButton(onClick = onDecline, enabled = !isAnswering, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_settings_ui_email_change_decline))
            }
        }
    }
}

/** One administrative action: what, by whom, on which account (when not the user's own), why and when. */
@Composable
private fun AccessLogRow(entry: AccessLogEntry, myEmail: String) {
    val dims = MaterialTheme.dims
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Icon(
            when (entry.action) {
                AccessLogAction.UPDATE -> Icons.Rounded.Edit
                AccessLogAction.DELETE -> Icons.Rounded.Delete
                AccessLogAction.OTHER -> Icons.Rounded.Info
            },
            contentDescription = null,
            tint = secondary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(stringResource(entry.action.titleRes), style = MaterialTheme.typography.bodyLarge)
            Text(entry.reason, style = MaterialTheme.typography.bodyMedium)
            for (line in detailLines(entry, myEmail)) {
                // "Address a@x.com → b@x.com" is heard "Address a@x.com to b@x.com", not "right arrow".
                Text(
                    line,
                    modifier = Modifier.readAs(spokenArrows(line)),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun detailLines(entry: AccessLogEntry, myEmail: String): List<String> = buildList {
    add(stringResource(R.string.feature_settings_ui_access_log_by, entry.actorEmail))
    // A member of a workspace the user owns, not the user.
    if (!entry.targetEmail.equals(myEmail, ignoreCase = true)) {
        add(stringResource(R.string.feature_settings_ui_access_log_target, entry.targetEmail))
    }
    entry.emailChange?.let { change ->
        val line = stringResource(R.string.feature_settings_ui_access_log_email, isolate(change.from), isolate(change.to))
        add(if (change.pending) "$line · ${stringResource(R.string.feature_settings_ui_access_log_email_pending)}" else line)
    }
    if (entry.otherChanges.isNotEmpty()) {
        add(stringResource(R.string.feature_settings_ui_access_log_other_changes, entry.otherChanges.joinToString()))
    }
    val locale = LocalLocale.current.platformLocale
    val at = remember(entry.atEpochMillis, locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(entry.atEpochMillis).atZone(ZoneId.systemDefault()))
    }
    add(entry.ip?.let { "$at · ${stringResource(R.string.feature_settings_ui_access_log_ip, it)}" } ?: at)
}

private val AccessLogAction.titleRes: Int
    get() = when (this) {
        AccessLogAction.UPDATE -> R.string.feature_settings_ui_access_log_update
        AccessLogAction.DELETE -> R.string.feature_settings_ui_access_log_delete
        AccessLogAction.OTHER -> R.string.feature_settings_ui_access_log_other
    }

@Composable
@ReadOnlyComposable
private fun messageText(message: AccountSecurityMessage): String = when (message) {
    is AccountSecurityMessage.Accepted -> stringResource(R.string.feature_settings_ui_email_change_accepted, message.email)
    AccountSecurityMessage.Declined -> stringResource(R.string.feature_settings_ui_email_change_declined)
    AccountSecurityMessage.Withdrawn -> stringResource(R.string.feature_settings_ui_email_change_withdrawn)
    AccountSecurityMessage.Replaced -> stringResource(R.string.feature_settings_ui_email_change_replaced)
    AccountSecurityMessage.Unavailable -> stringResource(R.string.feature_settings_ui_email_change_unavailable)
    is AccountSecurityMessage.Failed -> stringResource(message.error.messageRes)
}
