package com.usesecuro.feature.categories.repository

import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.categories.data.local.CategoryDao
import com.usesecuro.feature.categories.data.remote.CategoriesFetch
import com.usesecuro.feature.categories.data.remote.CategoriesRemoteDataSource
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.CategoryDraft
import com.usesecuro.feature.categories.repositoryapi.CategoryGroupDraft
import com.usesecuro.feature.categories.repositoryapi.CategoryUsage
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Cached categories; every background sync refreshes them. */
@Singleton
internal class OfflineFirstCategoriesRepository @Inject constructor(
    private val dao: CategoryDao,
    private val remote: CategoriesRemoteDataSource,
    private val sessionManager: SessionManager,
    private val syncRequester: SyncRequester,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : CategoriesRepository, Syncable {

    override fun observeCategories(): Flow<List<Category>> = dao.observeCategories().map { rows ->
        rows.map { Category(it.id, it.name, it.icon, it.color, it.groupId, it.isSystem, it.isHidden, it.treatAsTransfer, it.isIgnored) }
    }

    override fun observeGroups(): Flow<List<CategoryGroup>> = dao.observeGroups().map { rows ->
        rows.map { CategoryGroup(it.id, it.name, it.icon, it.color, it.position, it.isHidden, it.isSystem) }
    }

    override suspend fun refresh(): CategoriesError? = activity.track {
        when (val result = remote.fetch()) {
            is CategoriesFetch.Failure -> result.error
            is CategoriesFetch.Success -> {
                dao.replaceAll(result.categories, result.groups)
                null
            }
        }
    }

    override suspend fun createCategory(draft: CategoryDraft): CategoriesResult<String> =
        changed { remote.createCategory(draft.toJson(includeFlags = true)) }

    override suspend fun updateCategory(id: String, draft: CategoryDraft): CategoriesResult<Unit> =
        changed { remote.updateCategory(id, draft.toJson(includeFlags = true)) }

    override suspend fun rulesUsing(id: String): CategoriesResult<List<String>> = remote.ruleUsage(id)

    override suspend fun setCategoryHidden(id: String, hidden: Boolean, deactivateRules: Boolean): CategoriesResult<Unit> =
        changed { remote.updateCategory(id, buildJsonObject { put("is_hidden", JsonPrimitive(hidden)) }, deactivateRules) }

    override suspend fun usage(id: String): CategoriesResult<CategoryUsage> = remote.usage(id)

    override suspend fun deleteCategory(id: String, moveTo: String?): CategoriesResult<Unit> {
        val result = changed { remote.deleteCategory(id, moveTo) }
        // Securo moved transactions, budgets, recurring entries and rules: their caches follow on the next sync.
        if (result is CategoriesResult.Success && moveTo != null) syncRequester.requestSync()
        return result
    }

    override suspend fun createGroup(draft: CategoryGroupDraft): CategoriesResult<String> = changed { remote.createGroup(draft.toJson()) }

    override suspend fun updateGroup(id: String, draft: CategoryGroupDraft): CategoriesResult<Unit> = changed { remote.updateGroup(id, draft.toJson()) }

    override suspend fun setGroupHidden(id: String, hidden: Boolean): CategoriesResult<Unit> =
        changed { remote.updateGroup(id, buildJsonObject { put("is_hidden", JsonPrimitive(hidden)) }) }

    override suspend fun deleteGroup(id: String): CategoriesResult<Unit> = changed { remote.deleteGroup(id) }

    /**
     * An online change, then the cache follows the server (categories, groups, and what moved with
     * them). Tracked as sync activity, so a workspace switch waits and the refresh lands in the
     * workspace the change was made in.
     */
    private suspend fun <T> changed(call: suspend () -> CategoriesResult<T>): CategoriesResult<T> = activity.track {
        call().also { if (it is CategoriesResult.Success) refresh() }
    }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() == null
    }
}

private fun CategoryDraft.toJson(includeFlags: Boolean) = buildJsonObject {
    put("name", JsonPrimitive(name.trim()))
    put("icon", JsonPrimitive(icon))
    put("color", JsonPrimitive(color))
    put("group_id", groupId?.let(::JsonPrimitive) ?: JsonNull)
    if (includeFlags) {
        put("treat_as_transfer", JsonPrimitive(treatAsTransfer))
        put("is_ignored", JsonPrimitive(isIgnored))
    }
}

private fun CategoryGroupDraft.toJson() = buildJsonObject {
    put("name", JsonPrimitive(name.trim()))
    put("icon", JsonPrimitive(icon))
    put("color", JsonPrimitive(color))
}
