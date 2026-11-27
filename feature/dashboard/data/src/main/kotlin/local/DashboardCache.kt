package com.usesecuro.feature.dashboard.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * The last downloaded dashboard for one month, as the server's JSON. The server computes every
 * figure, so the app keeps its answer instead of recomputing it from transactions.
 */
@Entity(tableName = "dashboard_cache")
data class DashboardCacheEntity(
    /** First day of the month, `YYYY-MM-01`. */
    @PrimaryKey val month: String,
    val json: String,
    val fetchedAtEpochMillis: Long,
)

@Dao
interface DashboardCacheDao {
    @Query("SELECT * FROM dashboard_cache WHERE month = :month")
    fun observe(month: String): Flow<DashboardCacheEntity?>

    @Upsert
    suspend fun upsert(entry: DashboardCacheEntity)

    /** Keeps the [keep] most recently downloaded months, so the cache stays small. */
    @Query("DELETE FROM dashboard_cache WHERE month NOT IN (SELECT month FROM dashboard_cache ORDER BY fetchedAtEpochMillis DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    /** Retention: months before [month] (`YYYY-MM-01`). */
    @Query("DELETE FROM dashboard_cache WHERE month < :month")
    suspend fun deleteBefore(month: String)
}
