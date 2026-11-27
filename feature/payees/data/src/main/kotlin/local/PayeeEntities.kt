package com.usesecuro.feature.payees.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A payee as cached on the device; changes are made on the server first. */
@Entity(tableName = "payees")
data class PayeeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String?,
    val source: String,
    val isFavorite: Boolean,
    val notes: String?,
    val email: String?,
    val phone: String?,
    val address: String?,
    val website: String?,
    /** `kind=value` pairs, one per line. */
    val taxIds: String,
    val transactionCount: Int,
)

@Dao
interface PayeeDao {
    @Query("SELECT * FROM payees ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<PayeeEntity>>

    @Query("SELECT * FROM payees WHERE id = :id")
    fun observe(id: String): Flow<PayeeEntity?>

    @Upsert
    suspend fun upsertAll(payees: List<PayeeEntity>)

    @Query("DELETE FROM payees WHERE id NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)

    @Query("DELETE FROM payees")
    suspend fun deleteAll()

    /** The server's list replaces the cached one. */
    @Transaction
    suspend fun replaceAll(payees: List<PayeeEntity>) {
        if (payees.isEmpty()) deleteAll() else deleteExcept(payees.map { it.id })
        upsertAll(payees)
    }
}
