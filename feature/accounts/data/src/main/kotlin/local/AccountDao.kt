package com.usesecuro.feature.accounts.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    /** Everything except rows waiting to be deleted on the server. */
    @Query(
        "SELECT * FROM accounts WHERE syncState != 'PENDING_DELETE' " +
            "ORDER BY isClosed, COALESCE(displayName, name) COLLATE NOCASE",
    )
    fun observeVisible(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id AND syncState != 'PENDING_DELETE'")
    fun observe(id: String): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun get(id: String): AccountEntity?

    /** Local changes to push, oldest kind first: creates, then updates, then deletes. */
    @Query(
        "SELECT * FROM accounts WHERE syncState IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE') " +
            "ORDER BY CASE syncState WHEN 'PENDING_CREATE' THEN 0 WHEN 'PENDING_UPDATE' THEN 1 ELSE 2 END",
    )
    suspend fun pending(): List<AccountEntity>

    @Upsert
    suspend fun upsert(account: AccountEntity)

    @Upsert
    suspend fun upsertAll(accounts: List<AccountEntity>)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT id FROM accounts WHERE syncState != 'SYNCED'")
    suspend fun idsWithLocalChanges(): List<String>

    @Query("DELETE FROM accounts WHERE syncState = 'SYNCED' AND id NOT IN (:keep)")
    suspend fun deleteSyncedExcept(keep: List<String>)

    /**
     * Applies the server's full list. Server-computed values win for synced rows (spec section 6,
     * Conflicts); rows with local changes keep them until they are pushed or discarded.
     */
    @Transaction
    suspend fun replaceWithServer(accounts: List<AccountEntity>) {
        val localChanges = idsWithLocalChanges().toSet()
        deleteSyncedExcept(accounts.map { it.id })
        upsertAll(accounts.filterNot { it.id in localChanges })
    }

    /** Swaps an offline-created row for the server's copy once it has an id. */
    @Transaction
    suspend fun replace(localId: String, server: AccountEntity) {
        delete(localId)
        upsert(server)
    }

    @Query("SELECT primaryCurrency FROM accounts_meta WHERE id = 0")
    fun observePrimaryCurrency(): Flow<String?>

    @Upsert
    suspend fun upsertMeta(meta: AccountsMetaEntity)
}
