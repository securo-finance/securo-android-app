package com.usesecuro.feature.connections.ui

import com.usesecuro.core.designsystem.theme.listItemMotion
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.connections.repositoryapi.BankConnection

@Composable
internal fun ConnectionsRoute(
    onConnect: () -> Unit,
    onRenewWithToken: (provider: String, connectionId: String) -> Unit,
    onOpenSettings: (connectionId: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConnectionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Back from the browser (or the connect screen): a bank may have been connected meanwhile.
    var resumedOnce by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (resumedOnce) viewModel.refresh() else resumedOnce = true
        onPauseOrDispose {}
    }
    LaunchedEffect(uiState.openUrl) {
        uiState.openUrl?.let { viewModel.urlOpened(context.openInBrowser(it)) }
    }
    LaunchedEffect(uiState.renewWithToken) {
        uiState.renewWithToken?.let {
            viewModel.renewalShown()
            onRenewWithToken(it.provider, it.id)
        }
    }
    ConnectionsScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh() },
        onConnect = onConnect,
        onSync = viewModel::syncNow,
        onReconnect = viewModel::reconnect,
        onDisconnect = viewModel::disconnect,
        onOpenSettings = { onOpenSettings(it.id) },
        onOpenWeb = viewModel::openWeb,
        onDismissMessage = viewModel::dismissMessage,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConnectionsScreen(
    uiState: ConnectionsUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onConnect: () -> Unit,
    onSync: (BankConnection) -> Unit,
    onReconnect: (BankConnection) -> Unit,
    onDisconnect: (BankConnection) -> Unit,
    onOpenSettings: (BankConnection) -> Unit,
    onOpenWeb: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { messageText(it) }
    val tone = uiState.message?.tone ?: SnackbarTone.Neutral
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_connections_ui_error_offline)
    LaunchedEffect(message) {
        if (message != null) {
            if (offlineNotice.shouldShow(message, offlineText)) snackbarHostState.showSnackbar(message, tone)
            onDismissMessage()
        }
    }
    var confirmDisconnect by rememberSaveable { mutableStateOf<String?>(null) }
    val canWrite = LocalWorkspaceAccess.current.canWrite

    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_connections_ui_title),
                onBack = onBack,
                actions = {
                    if (uiState.webUrl != null) {
                        IconButton(onClick = onOpenWeb) {
                            Icon(
                                Icons.Rounded.OpenInBrowser,
                                contentDescription = stringResource(R.string.feature_connections_ui_open_web)
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // With nothing connected, the empty state has its own "Connect a bank" button; with no
            // provider set up on the server, there's nothing to connect with.
            if (canWrite && uiState.connections?.isEmpty() != true && !uiState.noProviders) {
                SecuroExtendedFab(
                    onClick = onConnect,
                    text = stringResource(R.string.feature_connections_ui_connect),
                )
            }
        },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val side = dims.spacing.l + dims.contentSidePadding(maxWidth)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = side,
                        end = side,
                        top = dims.spacing.l,
                        bottom = dims.layout.fabClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    val connections = uiState.connections
                    when {
                        connections == null && uiState.error != null -> emptyStateItem(key = ConnectionsScreenItem.ERROR.key) {
                            ErrorState(
                                message = connectionsErrorText(uiState.error, null),
                                onRetry = onRetry,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        connections == null -> item(key = ConnectionsScreenItem.LOADING.key) {
                            ShimmerList(
                                rows = 3
                            )
                        }

                        connections.isEmpty() && uiState.noProviders -> emptyStateItem(key = ConnectionsScreenItem.EMPTY.key) {
                            EmptyState(
                                message = stringResource(R.string.feature_connections_ui_unavailable),
                                title = stringResource(R.string.feature_connections_ui_empty_title),
                                modifier = Modifier.fillMaxWidth()
                                    .padding(top = dims.layout.loadingTop),
                            )
                        }

                        connections.isEmpty() -> emptyStateItem(key = ConnectionsScreenItem.EMPTY.key) {
                            EmptyState(
                                message = stringResource(R.string.feature_connections_ui_empty),
                                title = stringResource(R.string.feature_connections_ui_empty_title),
                                modifier = Modifier.fillMaxWidth()
                                    .padding(top = dims.layout.loadingTop),
                                actionText = stringResource(R.string.feature_connections_ui_connect).takeIf { canWrite },
                                onAction = onConnect.takeIf { canWrite },
                                icon = painterResource(SecuroIcons.Bank),
                            )
                        }

                        else -> items(connections, key = { it.id }) { connection ->
                            ConnectionCard(
                                connection = connection,
                                provider = uiState.providers[connection.provider],
                                canWrite = canWrite,
                                isBusy = uiState.busyId == connection.id,
                                actionsEnabled = uiState.busyId == null,
                                onSync = { onSync(connection) },
                                onReconnect = { onReconnect(connection) },
                                onDisconnect = { confirmDisconnect = connection.id },
                                onOpenSettings = { onOpenSettings(connection) },
                                modifier = listItemMotion(),
                            )
                        }
                    }
                }
            }
        }
    }

    confirmDisconnect?.let { id -> uiState.connections?.firstOrNull { it.id == id } }
        ?.let { connection ->
            val name = connectionName(connection, uiState.providers[connection.provider])
            SecuroAlertDialog(
                title = stringResource(R.string.feature_connections_ui_disconnect_title, name),
                confirmText = stringResource(R.string.feature_connections_ui_disconnect),
                onConfirm = {
                    confirmDisconnect = null
                    onDisconnect(connection)
                },
                onDismiss = { confirmDisconnect = null },
                text = stringResource(R.string.feature_connections_ui_disconnect_body),
                destructive = true,
            )
        }
}

@Composable
@ReadOnlyComposable
private fun messageText(message: ConnectionsMessage): String = when (message) {
    is ConnectionsMessage.Synced -> when {
        message.rateLimited -> stringResource(
            R.string.feature_connections_ui_rate_limited,
            message.name
        )

        message.mergedCount > 0 -> pluralStringResource(
            R.plurals.feature_connections_ui_synced_merged,
            message.mergedCount,
            message.name,
            message.mergedCount
        )

        else -> stringResource(R.string.feature_connections_ui_synced, message.name)
    }

    is ConnectionsMessage.Disconnected -> stringResource(
        R.string.feature_connections_ui_disconnected,
        message.name
    )

    is ConnectionsMessage.SettingsSaved -> stringResource(
        R.string.feature_connections_ui_settings_saved,
        message.name
    )

    is ConnectionsMessage.Failed -> connectionsErrorText(message.error, message.detail)
    ConnectionsMessage.NoBrowser -> stringResource(R.string.feature_connections_ui_no_browser)
    ConnectionsMessage.Connected -> stringResource(R.string.feature_connections_ui_connected)
    ConnectionsMessage.Reconnected -> stringResource(R.string.feature_connections_ui_reconnected)
}

/** Done gets the check, a failure the error mark; a sync the bank put off is plain news. */
internal val ConnectionsMessage.tone: SnackbarTone
    get() = when (this) {
        is ConnectionsMessage.Failed, ConnectionsMessage.NoBrowser -> SnackbarTone.Error
        is ConnectionsMessage.Synced -> if (rateLimited) SnackbarTone.Neutral else SnackbarTone.Success
        is ConnectionsMessage.Disconnected,
        is ConnectionsMessage.SettingsSaved,
        ConnectionsMessage.Connected,
        ConnectionsMessage.Reconnected,
        -> SnackbarTone.Success
    }

/** This file's fixed list rows, by key. */
private enum class ConnectionsScreenItem(val key: String) {
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
}
