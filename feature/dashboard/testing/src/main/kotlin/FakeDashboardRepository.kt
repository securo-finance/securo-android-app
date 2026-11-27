package com.usesecuro.feature.dashboard.testing

import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import com.usesecuro.feature.dashboard.repositoryapi.DashboardRepository
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/** Test double for [DashboardRepository], for use in other modules' tests. */
class FakeDashboardRepository : DashboardRepository {
    private val snapshots = MutableStateFlow<Map<LocalDate, DashboardSnapshot>>(emptyMap())

    /** Returned by the next [refresh] calls; `null` means success. */
    var nextRefreshError: DashboardError? = null

    /** Saved on a successful [refresh] of its month, as the real repository would download it. */
    var remoteSnapshots: Map<LocalDate, DashboardSnapshot> = emptyMap()

    val refreshedMonths = mutableListOf<LocalDate>()

    fun emit(snapshot: DashboardSnapshot) {
        snapshots.value = snapshots.value + (snapshot.month to snapshot)
    }

    override fun observe(month: LocalDate): Flow<DashboardSnapshot?> = snapshots.map { it[month] }

    override suspend fun refresh(month: LocalDate): DashboardError? {
        refreshedMonths += month
        val error = nextRefreshError
        if (error == null) remoteSnapshots[month]?.let(::emit)
        return error
    }
}
