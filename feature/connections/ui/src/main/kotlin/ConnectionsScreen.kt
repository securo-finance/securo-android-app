package com.usesecuro.feature.connections.ui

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
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.connections.repositoryapi.BankConnection

@Composable
internal fun ConnectionsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConnectionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Back from the browser: a bank may have been connected or renewed on the web meanwhile.
    var resumedOnce by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        if (resumedOnce) viewModel.refresh() else resumedOnce = true
        onPauseOrDispose {}
    }
    LaunchedEffect(uiState.openUrl) {
        uiState.openUrl?.let { viewModel.urlOpened(context.openInBrowser(it)) }
    }
    ConnectionsScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh() },
        onSync = viewModel::syncNow,
        onReconnect = { viewModel.reconnect() },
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
    onSync: (BankConnection) -> Unit,
    onReconnect: () -> Unit,
    onOpenWeb: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { messageText(it) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_connections_ui_error_offline)
    LaunchedEffect(message) {
        if (message != null) {
            if (offlineNotice.shouldShow(message, offlineText)) snackbarHostState.showSnackbar(message, SnackbarTone.Error)
            onDismissMessage()
        }
    }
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
                        connections == null && uiState.error != null -> item(key = ConnectionsScreenItem.ERROR.key) {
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

                        // Banks are connected and set up on the web: the app only lists them.
                        connections.isEmpty() -> emptyStateItem(key = ConnectionsScreenItem.EMPTY.key) {
                            EmptyState(
                                message = stringResource(R.string.feature_connections_ui_empty),
                                title = stringResource(R.string.feature_connections_ui_empty_title),
                                modifier = Modifier.fillMaxWidth()
                                    .padding(top = dims.layout.loadingTop),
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
                                // Renewing needs the web, where the bank was connected.
                                onReconnect = onReconnect.takeIf { uiState.webUrl != null },
                            )
                        }
                    }
                }
            }
        }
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

    is ConnectionsMessage.Failed -> connectionsErrorText(message.error, message.detail)
    ConnectionsMessage.NoBrowser -> stringResource(R.string.feature_connections_ui_no_browser)
}

/** This file's fixed list rows, by key. */
private enum class ConnectionsScreenItem(val key: String) {
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
}
