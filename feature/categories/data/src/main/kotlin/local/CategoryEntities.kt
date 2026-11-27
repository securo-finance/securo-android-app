package com.usesecuro.feature.categories.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val color: String,
    val groupId: String?,
    val isSystem: Boolean,
    val isHidden: Boolean,
    val treatAsTransfer: Boolean,
    val isIgnored: Boolean,
)

@Entity(tableName = "category_groups")
data class CategoryGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val color: String,
    val position: Int,
    val isHidden: Boolean,
    @ColumnInfo(defaultValue = "0") val isSystem: Boolean = false,
)

@Dao
interface CategoryDao {
    /** Grouped categories in their group's order, then ungrouped ones; by name within each. */
    @Query(
        "SELECT c.* FROM categories c LEFT JOIN category_groups g ON c.groupId = g.id " +
            "ORDER BY g.position IS NULL, g.position, c.name COLLATE NOCASE",
    )
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category_groups ORDER BY position, name COLLATE NOCASE")
    fun observeGroups(): Flow<List<CategoryGroupEntity>>

    @Upsert
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Upsert
    suspend fun upsertGroups(groups: List<CategoryGroupEntity>)

    @Query("DELETE FROM categories WHERE id NOT IN (:keep)")
    suspend fun deleteCategoriesExcept(keep: List<String>)

    @Query("DELETE FROM category_groups WHERE id NOT IN (:keep)")
    suspend fun deleteGroupsExcept(keep: List<String>)

    /** The server's lists replace the cached ones (changes are made on the server first). */
    @Transaction
    suspend fun replaceAll(categories: List<CategoryEntity>, groups: List<CategoryGroupEntity>) {
        deleteGroupsExcept(groups.map { it.id })
        upsertGroups(groups)
        deleteCategoriesExcept(categories.map { it.id })
        upsertCategories(categories)
    }
}
