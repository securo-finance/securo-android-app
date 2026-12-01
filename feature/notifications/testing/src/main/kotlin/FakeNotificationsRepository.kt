package com.usesecuro.feature.notifications.testing

import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationPreference
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import com.usesecuro.feature.notifications.repositoryapi.PreferencesResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory notifications: set [notifications], [available] and the next errors to drive a test. */
class FakeNotificationsRepository : NotificationsRepository {
    val notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val available = MutableStateFlow(true)

    var nextRefreshError: NotificationsError? = null
    var nextMarkError: NotificationsError? = null
    var refreshes = 0
        private set
    val markedRead = mutableListOf<String>()
    var nextPreferences: PreferencesResult = PreferencesResult.Success(
        NotificationKind.entries.map { NotificationPreference(it, enabled = true) },
    )
    var nextPreferenceError: NotificationsError? = null
    val preferenceChanges = mutableListOf<Pair<NotificationKind, Boolean>>()
    var markedAllRead = 0
        private set

    override fun observeNotifications(): Flow<List<AppNotification>> = notifications

    override fun observeUnreadCount(): Flow<Int> =
        notifications.map { list -> list.count { !it.isRead && !it.isResolved } }

    override fun observeAvailable(): Flow<Boolean> = available

    override suspend fun refresh(): NotificationsError? {
        refreshes++
        return nextRefreshError
    }

    override suspend fun markRead(id: String): NotificationsError? {
        nextMarkError?.let { return it }
        markedRead += id
        notifications.update { list -> list.map { if (it.id == id) it.copy(isRead = true) else it } }
        return null
    }

    override suspend fun preferences(): PreferencesResult = nextPreferences

    override suspend fun setPreference(kind: NotificationKind, enabled: Boolean): NotificationsError? {
        nextPreferenceError?.let { return it }
        preferenceChanges += kind to enabled
        return null
    }

    override suspend fun markAllRead(): NotificationsError? {
        nextMarkError?.let { return it }
        markedAllRead++
        notifications.update { list -> list.map { it.copy(isRead = true) } }
        return null
    }
}
