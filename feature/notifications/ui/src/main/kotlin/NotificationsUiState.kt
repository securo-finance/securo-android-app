package com.usesecuro.feature.notifications.ui

import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError

internal data class NotificationsUiState(
    /** `null` until the cache is read: the list shimmers. */
    val notifications: List<AppNotification>? = null,
    val isRefreshing: Boolean = false,
    /** The last refresh or mark failed; shown once, then cleared with [NotificationsAction.DismissError]. */
    val error: NotificationsError? = null,
) {
    val hasUnread: Boolean get() = notifications.orEmpty().any { !it.isRead && !it.isResolved }
}

internal sealed interface NotificationsAction {
    data object Refresh : NotificationsAction
    data object MarkAllRead : NotificationsAction
    data object DismissError : NotificationsAction
}
