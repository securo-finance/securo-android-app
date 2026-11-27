package com.usesecuro.feature.recurring.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/** A recurring rule as cached on the device; offline-created rows use a [LOCAL_ID_PREFIX] id. */
@Entity(tableName = "recurring_transactions")
data class RecurringEntity(
    @PrimaryKey val id: String,
    val description: String,
    val amount: BigDecimal,
    val currency: String,
    val type: String,
    val frequency: String,
    val weekendAdjustment: String,
    val dayOfMonth: Int?,
    /** `YYYY-MM-DD`. */
    val startDate: String,
    val endDate: String?,
    val accountId: String?,
    val categoryId: String?,
    val isActive: Boolean,
    val autoGenerate: Boolean,
    /** Server-computed; for offline-created rules, the start date until the server answers. */
    val nextOccurrence: String?,
    val amountPrimary: BigDecimal?,
    val syncState: SyncState,
    val syncError: String? = null,
    /** Local only: `skip_first` for a pending create. */
    val skipFirst: Boolean = false,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)

    companion object {
        const val LOCAL_ID_PREFIX = "local-"
    }
}

@Dao
interface RecurringDao {
    @Query(
        "SELECT * FROM recurring_transactions WHERE syncState != 'PENDING_DELETE' " +
            "ORDER BY isActive DESC, nextOccurrence IS NULL, nextOccurrence, description COLLATE NOCASE",
    )
    fun observeVisible(): Flow<List<RecurringEntity>>

    @Query("SELECT * FROM recurring_transactions WHERE id = :id AND syncState != 'PENDING_DELETE'")
    fun observe(id: String): Flow<RecurringEntity?>

    @Query("SELECT * FROM recurring_transactions WHERE id = :id")
    suspend fun get(id: String): RecurringEntity?

    @Query("SELECT * FROM recurring_transactions WHERE syncState != 'PENDING_DELETE'")
    suspend fun visible(): List<RecurringEntity>

    @Query(
        "SELECT * FROM recurring_transactions WHERE syncState IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE') " +
            "ORDER BY CASE syncState WHEN 'PENDING_CREATE' THEN 0 WHEN 'PENDING_UPDATE' THEN 1 ELSE 2 END",
    )
    suspend fun pending(): List<RecurringEntity>

    @Upsert
    suspend fun upsert(rule: RecurringEntity)

    @Upsert
    suspend fun upsertAll(rules: List<RecurringEntity>)

    @Query("DELETE FROM recurring_transactions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT id FROM recurring_transactions WHERE syncState != 'SYNCED'")
    suspend fun idsWithLocalChanges(): List<String>

    @Query("DELETE FROM recurring_transactions WHERE syncState = 'SYNCED' AND id NOT IN (:keep)")
    suspend fun deleteSyncedExcept(keep: List<String>)

    @Transaction
    suspend fun replaceWithServer(rules: List<RecurringEntity>) {
        val localChanges = idsWithLocalChanges().toSet()
        deleteSyncedExcept(rules.map { it.id })
        upsertAll(rules.filterNot { it.id in localChanges })
    }

    @Transaction
    suspend fun replace(localId: String, server: RecurringEntity) {
        delete(localId)
        upsert(server)
    }
}
