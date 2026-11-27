package com.usesecuro.core.common.cache

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * How long synced data stays on the device (Preferences › "Keep data on this device"). Months
 * outside the window still download when opened; the next sync pass drops them again.
 */
fun interface CacheRetention {
    /** Months kept before the current one; `null` keeps everything. */
    suspend fun keepMonths(): Int?
}

/**
 * Drops one feature's synced, month-keyed data older than a month. Contributed with
 * `@Binds @IntoSet` / `@Provides @IntoSet`; the sync pass runs every pruner after syncing a
 * workspace, pinned to it. Never drops rows with local changes (`PENDING_*`, `CONFLICT`).
 */
fun interface CachePruner {
    /** Drops what belongs to months before [month] (a first day of a month). */
    suspend fun pruneBefore(month: LocalDate)
}

/** The first month kept: [keepMonths] before [currentMonth]; `null` (forever) keeps everything. */
fun retentionCutoff(currentMonth: LocalDate, keepMonths: Int?): LocalDate? =
    keepMonths?.takeIf { it > 0 }?.let { LocalDate(currentMonth.year, currentMonth.month, 1).minus(DatePeriod(months = it)) }
