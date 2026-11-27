package com.usesecuro.feature.rules.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A rule as cached on the device; conditions and actions keep Securo's JSON. */
@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val conditionsOp: String,
    val conditionsJson: String,
    val actionsJson: String,
    val priority: Int,
    val isActive: Boolean,
)

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY priority, name COLLATE NOCASE")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE id = :id")
    fun observe(id: String): Flow<RuleEntity?>

    @Upsert
    suspend fun upsertAll(rules: List<RuleEntity>)

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM rules WHERE id NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)

    @Query("DELETE FROM rules")
    suspend fun deleteAll()

    /** The server's list replaces the cached one. */
    @Transaction
    suspend fun replaceAll(rules: List<RuleEntity>) {
        if (rules.isEmpty()) deleteAll() else deleteExcept(rules.map { it.id })
        upsertAll(rules)
    }
}
