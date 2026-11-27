package com.usesecuro.feature.reports.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The last download of one report query (type, range, interval), as the server's JSON. */
@Entity(tableName = "report_cache")
data class ReportCacheEntity(
    @PrimaryKey val queryKey: String,
    val json: String,
    val fetchedAtEpochMillis: Long,
)

@Dao
interface ReportCacheDao {
    @Query("SELECT * FROM report_cache WHERE queryKey = :key")
    fun observe(key: String): Flow<ReportCacheEntity?>

    @Upsert
    suspend fun upsert(entry: ReportCacheEntity)

    /** Keeps the [keep] most recently downloaded reports. */
    @Query("DELETE FROM report_cache WHERE queryKey NOT IN (SELECT queryKey FROM report_cache ORDER BY fetchedAtEpochMillis DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}
