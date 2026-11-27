package com.usesecuro.feature.budgets.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/**
 * A budget row as cached on the device. Rows created offline use a [LOCAL_ID_PREFIX] id until the
 * server assigns one.
 */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val amount: BigDecimal,
    /** `YYYY-MM-01`; text order is month order. */
    val month: String,
    val isRecurring: Boolean,
    val syncState: SyncState,
    /** A `BudgetSyncError` name, when [syncState] is `CONFLICT`. */
    val syncError: String? = null,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)

    companion object {
        const val LOCAL_ID_PREFIX = "local-"
    }
}

/** The server's spending figures for one month, as its JSON. */
@Entity(tableName = "budget_spending_cache")
data class BudgetSpendingCacheEntity(
    @PrimaryKey val month: String,
    val json: String,
    val fetchedAtEpochMillis: Long,
)

@Dao
interface BudgetDao {
    /** Everything except rows waiting to be deleted on the server. */
    @Query("SELECT * FROM budgets WHERE syncState != 'PENDING_DELETE'")
    fun observeVisible(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE id = :id AND syncState != 'PENDING_DELETE'")
    fun observe(id: String): Flow<BudgetEntity?>

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun get(id: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE syncState != 'PENDING_DELETE'")
    suspend fun visible(): List<BudgetEntity>

    /** Local changes to push: creates, then updates, then deletes. */
    @Query(
        "SELECT * FROM budgets WHERE syncState IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE') " +
            "ORDER BY CASE syncState WHEN 'PENDING_CREATE' THEN 0 WHEN 'PENDING_UPDATE' THEN 1 ELSE 2 END",
    )
    suspend fun pending(): List<BudgetEntity>

    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Upsert
    suspend fun upsertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT id FROM budgets WHERE syncState != 'SYNCED'")
    suspend fun idsWithLocalChanges(): List<String>

    @Query("DELETE FROM budgets WHERE syncState = 'SYNCED' AND id NOT IN (:keep)")
    suspend fun deleteSyncedExcept(keep: List<String>)

    /** Applies the server's full list; rows with local changes keep them until pushed or discarded. */
    @Transaction
    suspend fun replaceWithServer(budgets: List<BudgetEntity>) {
        val localChanges = idsWithLocalChanges().toSet()
        deleteSyncedExcept(budgets.map { it.id })
        upsertAll(budgets.filterNot { it.id in localChanges })
    }

    /** Swaps an offline-created row for the server's copy. */
    @Transaction
    suspend fun replace(localId: String, server: BudgetEntity) {
        delete(localId)
        upsert(server)
    }

    @Query("SELECT * FROM budget_spending_cache WHERE month = :month")
    fun observeSpending(month: String): Flow<BudgetSpendingCacheEntity?>

    @Upsert
    suspend fun upsertSpending(entry: BudgetSpendingCacheEntity)

    /** Keeps the [keep] most recently downloaded months. */
    @Query(
        "DELETE FROM budget_spending_cache WHERE month NOT IN " +
            "(SELECT month FROM budget_spending_cache ORDER BY fetchedAtEpochMillis DESC LIMIT :keep)",
    )
    suspend fun trimSpending(keep: Int)

    /** Retention: spending figures of months before [month] (`YYYY-MM-01`); budgets stay. */
    @Query("DELETE FROM budget_spending_cache WHERE month < :month")
    suspend fun deleteSpendingBefore(month: String)
}
