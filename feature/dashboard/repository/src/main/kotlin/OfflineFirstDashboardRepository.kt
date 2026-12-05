package com.usesecuro.feature.dashboard.repository

import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.dashboard.data.local.DashboardCacheDao
import com.usesecuro.feature.dashboard.data.local.DashboardCacheEntity
import com.usesecuro.feature.dashboard.data.mapper.toSnapshot
import com.usesecuro.feature.dashboard.data.remote.DashboardBundleDto
import com.usesecuro.feature.dashboard.data.remote.DashboardFetch
import com.usesecuro.feature.dashboard.data.remote.DashboardRemoteDataSource
import com.usesecuro.feature.dashboard.data.remote.LayoutItemDto
import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import com.usesecuro.feature.dashboard.repositoryapi.DashboardRepository
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Clock in epoch millis and today's date; injectable for tests. */
interface DashboardClock {
    fun nowMillis(): Long
    fun currentMonth(): LocalDate
}

/**
 * Offline-first dashboard: the screen reads the last saved copy of a month instantly; refreshing
 * replaces it. Part of every background sync, which keeps the current month fresh.
 */
@Singleton
internal class OfflineFirstDashboardRepository @Inject constructor(
    private val dao: DashboardCacheDao,
    private val remote: DashboardRemoteDataSource,
    private val clock: DashboardClock,
    private val sessionManager: SessionManager,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : DashboardRepository, Syncable {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observe(month: LocalDate): Flow<DashboardSnapshot?> =
        dao.observe(month.toString()).map { entry ->
            entry?.let {
                try {
                    json.decodeFromString(DashboardBundleDto.serializer(), it.json).toSnapshot(it.fetchedAtEpochMillis)
                } catch (_: SerializationException) {
                    // A copy saved by an older app version: ignore it; the next refresh replaces it.
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }

    override suspend fun refresh(month: LocalDate): DashboardError? = activity.track {
        when (val result = remote.fetch(month)) {
            is DashboardFetch.Failure -> result.error
            is DashboardFetch.Success -> {
                // The arrangement couldn't be read this time: the one saved with this month stays.
                val bundle = if (result.layoutKnown) result.bundle else result.bundle.copy(layout = savedLayout(month))
                dao.upsert(
                    DashboardCacheEntity(
                        month = month.toString(),
                        json = json.encodeToString(DashboardBundleDto.serializer(), bundle),
                        fetchedAtEpochMillis = clock.nowMillis(),
                    ),
                )
                dao.trim(keep = CACHED_MONTHS)
                null
            }
        }
    }

    private suspend fun savedLayout(month: LocalDate): List<LayoutItemDto>? =
        dao.observe(month.toString()).first()?.let { entry ->
            try {
                json.decodeFromString(DashboardBundleDto.serializer(), entry.json).layout
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh(clock.currentMonth()) == null
    }

    private companion object {
        /** About a year of browsing back, offline. */
        const val CACHED_MONTHS = 13
    }
}
