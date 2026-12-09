package com.usesecuro.feature.notifications.ui

import com.usesecuro.core.designsystem.theme.listItemMotion
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.material.icons.rounded.NotificationsNone
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.component.isExpandedWindow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.INACTIVE_ALPHA
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError

@Composable
internal fun NotificationsRoute(
    onNavigate: (NavKey) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    NotificationsScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onOpen = { notification -> viewModel.open(notification)?.let(onNavigate) },
        onBack = onBack,
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    )
}

@Composable
internal fun NotificationsScreen(
    uiState: NotificationsUiState,
    onAction: (NotificationsAction) -> Unit,
    onOpen: (AppNotification) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_notifications_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onAction(NotificationsAction.DismissError)
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_notifications_ui_title),
                onBack = onBack,
                actions = {
                    if (uiState.hasUnread) {
                        IconButton(onClick = { onAction(NotificationsAction.MarkAllRead) }) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = stringResource(R.string.feature_notifications_ui_mark_all_read))
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.feature_notifications_ui_settings_title))
                    }
                },
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        val notifications = uiState.notifications
        if (notifications == null) {
            ShimmerList(Modifier.padding(padding))
        } else {
            SecuroPullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { onAction(NotificationsAction.Refresh) },
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                if (notifications.isEmpty()) {
                    NoNotifications()
                } else {
                    NotificationList(notifications, onOpen)
                }
            }
        }
    }
}

@Composable
private fun NoNotifications(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    // Scrollable, so pulling down still refreshes an empty list; centered in the page on expanded
    // windows (a tablet in landscape), near the top elsewhere.
    val expanded = isExpandedWindow()
    BoxWithConstraints(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = if (expanded) maxHeight else 0.dp),
            contentAlignment = if (expanded) Alignment.Center else Alignment.TopCenter,
        ) {
            EmptyState(
                title = stringResource(R.string.feature_notifications_ui_empty_title),
                message = stringResource(R.string.feature_notifications_ui_empty_body),
                modifier = Modifier.contentWidth().padding(dims.spacing.xl).padding(top = if (expanded) 0.dp else dims.spacing.xxxl),
                icon = rememberVectorPainter(Icons.Rounded.NotificationsNone),
            )
        }
    }
}

@Composable
private fun NotificationList(
    notifications: List<AppNotification>,
    onOpen: (AppNotification) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = remember { System.currentTimeMillis() }
    LazyColumn(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        items(notifications, key = { it.id }) { notification ->
            // A new notice fades in and the ones below glide down, instead of the list jumping.
            Column(listItemMotion(), horizontalAlignment = Alignment.CenterHorizontally) {
                NotificationRow(notification, now = now, onClick = { onOpen(notification) })
                HorizontalDivider(Modifier.contentWidth())
            }
        }
    }
}

/** One notification: what it's about, when, and a dot while unread. A resolved one is dimmed: history. */
@Composable
private fun NotificationRow(
    notification: AppNotification,
    now: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val text = notificationText(notification.details)
    val unread = !notification.isRead && !notification.isResolved
    Row(
        modifier = modifier
            .contentWidth()
            .clickable(onClick = onClick)
            .alpha(if (notification.isResolved) INACTIVE_ALPHA else 1f)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(dims.avatar.large).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                notification.details.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(dims.icon.regular),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(
                text.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
            )
            text.detail?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                notifiedText(notification.notifiedAtEpochMillis, now),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (unread) {
            val unreadText = stringResource(R.string.feature_notifications_ui_unread)
            Box(
                Modifier
                    .padding(top = dims.spacing.xs)
                    .size(dims.spacing.s)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .semantics { contentDescription = unreadText },
            )
        }
    }
}

/** "Just now" under a minute (Android would say "0 minutes ago"), then "5 minutes ago", "Yesterday"… */
@Composable
private fun notifiedText(notifiedAtEpochMillis: Long, now: Long): String =
    if (now - notifiedAtEpochMillis < DateUtils.MINUTE_IN_MILLIS) {
        stringResource(R.string.feature_notifications_ui_just_now)
    } else {
        DateUtils.getRelativeTimeSpanString(notifiedAtEpochMillis, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }

internal val NotificationsError.messageRes: Int
    get() = when (this) {
        NotificationsError.OFFLINE -> R.string.feature_notifications_ui_error_offline
        NotificationsError.UNTRUSTED_CERTIFICATE -> R.string.feature_notifications_ui_error_certificate
        NotificationsError.SERVER_ERROR -> R.string.feature_notifications_ui_error_server
    }
