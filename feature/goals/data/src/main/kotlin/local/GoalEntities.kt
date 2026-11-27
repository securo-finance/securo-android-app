package com.usesecuro.feature.goals.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/** A goal as cached on the device; offline-created rows use a [LOCAL_ID_PREFIX] id. */
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetAmount: BigDecimal,
    val currentAmount: BigDecimal,
    val currency: String,
    /** `YYYY-MM-DD`. */
    val targetDate: String?,
    val trackingType: String,
    val accountId: String?,
    val assetId: String?,
    val assetGroupId: String?,
    val status: String,
    val icon: String?,
    val color: String?,
    val position: Int,
    /** ISO date-time; orders goals with the same position, like the server. */
    val createdAt: String,
    /** Server-computed. */
    val monthlyContribution: BigDecimal?,
    val onTrack: String?,
    val accountName: String?,
    val assetName: String?,
    val assetGroupName: String?,
    val syncState: SyncState,
    val syncError: String? = null,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)

    companion object {
        const val LOCAL_ID_PREFIX = "local-"
    }
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals WHERE syncState != 'PENDING_DELETE' ORDER BY position, createdAt")
    fun observeVisible(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE id = :id AND syncState != 'PENDING_DELETE'")
    fun observe(id: String): Flow<GoalEntity?>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun get(id: String): GoalEntity?

    @Query(
        "SELECT * FROM goals WHERE syncState IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE') " +
            "ORDER BY CASE syncState WHEN 'PENDING_CREATE' THEN 0 WHEN 'PENDING_UPDATE' THEN 1 ELSE 2 END",
    )
    suspend fun pending(): List<GoalEntity>

    @Upsert
    suspend fun upsert(goal: GoalEntity)

    @Upsert
    suspend fun upsertAll(goals: List<GoalEntity>)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT id FROM goals WHERE syncState != 'SYNCED'")
    suspend fun idsWithLocalChanges(): List<String>

    @Query("DELETE FROM goals WHERE syncState = 'SYNCED' AND id NOT IN (:keep)")
    suspend fun deleteSyncedExcept(keep: List<String>)

    /** The server's goals, keeping rows with changes still to push. */
    @Transaction
    suspend fun replaceWithServer(goals: List<GoalEntity>) {
        val localChanges = idsWithLocalChanges().toSet()
        deleteSyncedExcept(goals.map { it.id })
        upsertAll(goals.filterNot { it.id in localChanges })
    }

    @Transaction
    suspend fun replace(localId: String, server: GoalEntity) {
        delete(localId)
        upsert(server)
    }
}
