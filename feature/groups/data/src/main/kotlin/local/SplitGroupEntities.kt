package com.usesecuro.feature.groups.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A split group as cached on the device, its members kept as the server's JSON. */
@Entity(tableName = "split_groups")
data class SplitGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val defaultCurrency: String,
    val color: String,
    val notes: String?,
    val isArchived: Boolean,
    val isOwner: Boolean,
    val membersJson: String,
)

@Dao
interface SplitGroupDao {
    @Query("SELECT * FROM split_groups ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<SplitGroupEntity>>

    @Query("SELECT * FROM split_groups WHERE id = :id")
    fun observe(id: String): Flow<SplitGroupEntity?>

    @Upsert
    suspend fun upsertAll(groups: List<SplitGroupEntity>)

    @Query("DELETE FROM split_groups WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM split_groups WHERE id NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)

    @Query("DELETE FROM split_groups")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(groups: List<SplitGroupEntity>) {
        if (groups.isEmpty()) deleteAll() else deleteExcept(groups.map { it.id })
        upsertAll(groups)
    }
}
