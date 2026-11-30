package com.usesecuro.feature.notifications.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * A notification as the server last sent it. [data] is its facts as JSON (`{"name": …}`), read by
 * the repository; the server's list replaces the cached one on every refresh.
 */
@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val data: String,
    val notifiedAtEpochMillis: Long,
    val readAtEpochMillis: Long?,
    val resolvedAtEpochMillis: Long?,
)

/**
 * Whether this workspace's server has notifications (Securo 0.23 or newer), and up to when they
 * were announced on the phone ([announcedUntilEpochMillis], `null` before the first check); one row.
 */
@Entity(tableName = "notifications_meta")
data class NotificationsMetaEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val available: Boolean,
    val announcedUntilEpochMillis: Long? = null,
) {
    companion object {
        const val SINGLE_ROW = 0
    }
}

@Dao
interface NotificationDao {
    /** Open ones first (the bell's), then the resolved history; newest first in each. */
    @Query("SELECT * FROM notifications ORDER BY resolvedAtEpochMillis IS NOT NULL, notifiedAtEpochMillis DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE readAtEpochMillis IS NULL AND resolvedAtEpochMillis IS NULL")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT available FROM notifications_meta WHERE id = ${NotificationsMetaEntity.SINGLE_ROW}")
    fun observeAvailable(): Flow<Boolean?>

    // Inserted once, then only [available] changes: a refresh keeps how far they were announced.
    @Query("INSERT OR IGNORE INTO notifications_meta (id, available) VALUES (${NotificationsMetaEntity.SINGLE_ROW}, :available)")
    suspend fun insertMeta(available: Boolean)

    @Query("UPDATE notifications_meta SET available = :available WHERE id = ${NotificationsMetaEntity.SINGLE_ROW}")
    suspend fun updateAvailable(available: Boolean)

    @Query("SELECT announcedUntilEpochMillis FROM notifications_meta WHERE id = ${NotificationsMetaEntity.SINGLE_ROW}")
    suspend fun announcedUntil(): Long?

    @Query("UPDATE notifications_meta SET announcedUntilEpochMillis = :at WHERE id = ${NotificationsMetaEntity.SINGLE_ROW}")
    suspend fun setAnnouncedUntil(at: Long)

    @Query("SELECT * FROM notifications")
    suspend fun all(): List<NotificationEntity>

    @Upsert
    suspend fun upsertAll(notifications: List<NotificationEntity>)

    @Query("DELETE FROM notifications WHERE id NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)

    @Query("DELETE FROM notifications")
    suspend fun deleteAll()

    @Query("UPDATE notifications SET readAtEpochMillis = :at WHERE id = :id AND readAtEpochMillis IS NULL")
    suspend fun markRead(id: String, at: Long)

    @Query("UPDATE notifications SET readAtEpochMillis = :at WHERE readAtEpochMillis IS NULL")
    suspend fun markAllRead(at: Long)

    /** The server's list replaces the cached one; an older server leaves nothing behind. */
    @Transaction
    suspend fun replaceAll(notifications: List<NotificationEntity>, available: Boolean) {
        if (notifications.isEmpty()) deleteAll() else deleteExcept(notifications.map { it.id })
        upsertAll(notifications)
        insertMeta(available)
        updateAvailable(available)
    }
}
