package com.usesecuro.feature.notifications.repository

import com.usesecuro.core.model.SessionState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.notifications.data.local.NotificationDao
import com.usesecuro.feature.notifications.data.remote.NotificationsFetch
import com.usesecuro.feature.notifications.data.remote.NotificationsRemoteDataSource
import com.usesecuro.feature.notifications.data.remote.PreferencesFetch
import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import com.usesecuro.feature.notifications.repositoryapi.PreferencesResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cached notifications of the active workspace, refreshed by each sync pass. Marking read goes to
 * the server first and the cache follows; the server re-checks its conditions hourly.
 */
@Singleton
internal class OfflineFirstNotificationsRepository @Inject constructor(
    private val dao: NotificationDao,
    private val remote: NotificationsRemoteDataSource,
    private val sessionManager: SessionManager,
    private val json: Json,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : NotificationsRepository, Syncable {

    override fun observeNotifications(): Flow<List<AppNotification>> =
        dao.observeAll().map { rows -> rows.map { it.toModel(json) } }

    override fun observeUnreadCount(): Flow<Int> = dao.observeUnreadCount()

    override fun observeAvailable(): Flow<Boolean> = dao.observeAvailable().map { it == true }

    override suspend fun refresh(): NotificationsError? = activity.track {
        when (val result = remote.list()) {
            is NotificationsFetch.Success -> {
                dao.replaceAll(result.notifications.mapNotNull { it.toEntity() }, available = true)
                null
            }

            // An older server: no bell, nothing cached.
            NotificationsFetch.Unsupported -> {
                dao.replaceAll(emptyList(), available = false)
                null
            }

            is NotificationsFetch.Failure -> result.error
        }
    }

    override suspend fun markRead(id: String): NotificationsError? = activity.track {
        remote.markRead(id).also { error -> if (error == null) dao.markRead(id, System.currentTimeMillis()) }
    }

    override suspend fun markAllRead(): NotificationsError? = activity.track {
        remote.markAllRead().also { error -> if (error == null) dao.markAllRead(System.currentTimeMillis()) }
    }

    override suspend fun preferences(): PreferencesResult = when (val result = remote.preferences()) {
        // A kind newer than this app has no words here, so it isn't offered.
        is PreferencesFetch.Success -> PreferencesResult.Success(result.preferences.toPreferences())

        PreferencesFetch.Unsupported -> PreferencesResult.Unsupported
        is PreferencesFetch.Failure -> PreferencesResult.Failure(result.error)
    }

    // The server hides a kind turned off (and shows it again when turned on) at once: the list follows.
    override suspend fun setPreference(kind: NotificationKind, enabled: Boolean): NotificationsError? =
        remote.setInAppPreference(kind.wireName, enabled).also { error -> if (error == null) refresh() }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() == null
    }
}
