package com.usesecuro.feature.transactions.repository

import kotlinx.datetime.LocalDate
import com.usesecuro.core.common.cache.CachePruner
import com.usesecuro.feature.transactions.data.local.TransactionDao
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Retention (spec section 6, Preferences › "Keep data on this device"): synced rows listed before
 * the cutoff, and the months downloaded before it, leave the device; opening such a month
 * downloads it again. Rows with local changes stay until they're sent. What the user opened lately
 * stays too: a month downloaded in the last day ([RECENT_MILLIS]), and everything while a server
 * search from that time may be on screen ([RecentServerSearch]), so a sync never empties the
 * month or the results being looked at.
 */
internal class TransactionsRetention @Inject constructor(
    private val dao: TransactionDao,
    private val clock: TransactionsClock,
    private val recentSearch: RecentServerSearch,
) : CachePruner {
    override suspend fun pruneBefore(month: LocalDate) {
        val since = clock.nowMillis() - RECENT_MILLIS
        if (recentSearch.lastAtMillis >= since) return
        val cutoff = month.toString()
        dao.deleteSyncedBefore(cutoff, keepFetchedSince = since)
        dao.deleteMonthsBefore(cutoff, keepFetchedSince = since)
    }

    private companion object {
        const val RECENT_MILLIS = 24L * 60 * 60 * 1000
    }
}

/** When the last server search stored its matches (they belong to no month); kept in memory. */
@Singleton
internal class RecentServerSearch @Inject constructor() {
    @Volatile
    var lastAtMillis: Long = Long.MIN_VALUE
}
