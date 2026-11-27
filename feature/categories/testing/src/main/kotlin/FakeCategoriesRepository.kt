package com.usesecuro.feature.categories.testing

import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.CategoryDraft
import com.usesecuro.feature.categories.repositoryapi.CategoryGroupDraft
import com.usesecuro.feature.categories.repositoryapi.CategoryUsage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Test double for [CategoriesRepository]. */
class FakeCategoriesRepository : CategoriesRepository {
    val categories = MutableStateFlow<List<Category>>(emptyList())
    val groups = MutableStateFlow<List<CategoryGroup>>(emptyList())
    var nextRefreshError: CategoriesError? = null
    var refreshCount = 0
        private set

    override fun observeCategories(): Flow<List<Category>> = categories

    override fun observeGroups(): Flow<List<CategoryGroup>> = groups

    override suspend fun refresh(): CategoriesError? {
        refreshCount++
        return nextRefreshError
    }

    var nextWriteError: CategoriesResult.Failure? = null
    var rules: List<String> = emptyList()
    val created = mutableListOf<CategoryDraft>()
    val updated = mutableListOf<Pair<String, CategoryDraft>>()
    val hidden = mutableListOf<Triple<String, Boolean, Boolean>>()
    /** Each delete with the category it moved everything to (`null` when none). */
    val deleted = mutableListOf<Pair<String, String?>>()
    var usage: CategoriesResult<CategoryUsage> = CategoriesResult.Success(CategoryUsage())
    val createdGroups = mutableListOf<CategoryGroupDraft>()

    private fun <T> result(value: T): CategoriesResult<T> = nextWriteError ?: CategoriesResult.Success(value)

    override suspend fun createCategory(draft: CategoryDraft): CategoriesResult<String> {
        created += draft
        return result("new-${created.size}")
    }

    override suspend fun updateCategory(id: String, draft: CategoryDraft): CategoriesResult<Unit> {
        updated += id to draft
        return result(Unit)
    }

    override suspend fun rulesUsing(id: String): CategoriesResult<List<String>> = CategoriesResult.Success(rules)

    override suspend fun setCategoryHidden(id: String, hidden: Boolean, deactivateRules: Boolean): CategoriesResult<Unit> {
        this.hidden += Triple(id, hidden, deactivateRules)
        return result(Unit)
    }

    override suspend fun usage(id: String): CategoriesResult<CategoryUsage> = usage

    override suspend fun deleteCategory(id: String, moveTo: String?): CategoriesResult<Unit> {
        deleted += id to moveTo
        return result(Unit)
    }

    override suspend fun createGroup(draft: CategoryGroupDraft): CategoriesResult<String> {
        createdGroups += draft
        return result("group-${createdGroups.size}")
    }

    override suspend fun updateGroup(id: String, draft: CategoryGroupDraft): CategoriesResult<Unit> = result(Unit)

    override suspend fun setGroupHidden(id: String, hidden: Boolean): CategoriesResult<Unit> = result(Unit)

    override suspend fun deleteGroup(id: String): CategoriesResult<Unit> = result(Unit)

    companion object {
        fun category(
            id: String,
            name: String = id,
            color: String = "#6366F1",
            groupId: String? = null,
            isHidden: Boolean = false,
            treatAsTransfer: Boolean = false,
            isIgnored: Boolean = false,
            isSystem: Boolean = false,
        ) = Category(id, name, "circle-help", color, groupId, isSystem, isHidden, treatAsTransfer, isIgnored)
    }
}
