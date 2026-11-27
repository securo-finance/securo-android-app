package com.usesecuro.feature.categories.repositoryapi

import kotlinx.coroutines.flow.Flow

/** A Securo category (`CategoryRead`). Categories are flat; a group only organizes them. */
data class Category(
    val id: String,
    val name: String,
    /** Lucide icon name, as the web uses it. */
    val icon: String,
    /** `#RRGGBB`. */
    val color: String,
    val groupId: String?,
    val isSystem: Boolean,
    val isHidden: Boolean,
    /** Moves money between the user's own accounts: never income or spending. */
    val treatAsTransfer: Boolean,
    /** Left out of every total. */
    val isIgnored: Boolean,
) {
    /** Only these categories accumulate spending (and so are worth budgeting). */
    val countsAsSpending: Boolean get() = !treatAsTransfer && !isIgnored
}

data class CategoryGroup(
    val id: String,
    val name: String,
    val icon: String,
    val color: String,
    val position: Int,
    val isHidden: Boolean,
    /** Securo's own groups: they can be hidden, not deleted. */
    val isSystem: Boolean = false,
)

/** What the category form edits; hiding goes through [CategoriesRepository.setCategoryHidden]. */
data class CategoryDraft(
    val name: String,
    /** Lucide name. */
    val icon: String,
    val color: String,
    val groupId: String?,
    val treatAsTransfer: Boolean = false,
    val isIgnored: Boolean = false,
)

/**
 * What still points at a category (`GET /api/categories/{id}/usage`, Securo 0.16.3), counted on
 * the server across the whole workspace. [rules] are the names of the rules that assign it.
 */
data class CategoryUsage(
    val transactions: Int = 0,
    val budgets: Int = 0,
    val recurring: Int = 0,
    val rules: List<String> = emptyList(),
) {
    /** Securo deletes an unused category without asking where anything goes. */
    val isEmpty: Boolean get() = transactions == 0 && budgets == 0 && recurring == 0 && rules.isEmpty()
}

data class CategoryGroupDraft(val name: String, val icon: String, val color: String)

enum class CategoriesError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
    READ_ONLY,
    /** Transactions or budgets still use it. */
    IN_USE,
    /** Securo refused it (the message says why). */
    REJECTED,
    NOT_FOUND,
}

sealed interface CategoriesResult<out T> {
    data class Success<T>(val value: T) : CategoriesResult<T>

    data class Failure(val error: CategoriesError, val message: String? = null) : CategoriesResult<Nothing>
}

/**
 * Bridge to the categories feature. Reads come from the local database, hidden categories included
 * (budgets and transactions may still reference them); [refresh] pulls the server's list. Changes
 * go to the server right away (online only): other features reference categories by id, so they
 * must exist on the server before anything can use them.
 */
interface CategoriesRepository {
    /** Every category, groups' order first, then by name. */
    fun observeCategories(): Flow<List<Category>>

    fun observeGroups(): Flow<List<CategoryGroup>>

    /** `null` on success. */
    suspend fun refresh(): CategoriesError?

    /** Returns the new category's id. */
    suspend fun createCategory(draft: CategoryDraft): CategoriesResult<String>

    suspend fun updateCategory(id: String, draft: CategoryDraft): CategoriesResult<Unit>

    /** Names of the active rules that assign the category, to offer retiring them when hiding it. */
    suspend fun rulesUsing(id: String): CategoriesResult<List<String>>

    /** [deactivateRules] also turns off the rules that assign it. */
    suspend fun setCategoryHidden(id: String, hidden: Boolean, deactivateRules: Boolean = false): CategoriesResult<Unit>

    /** What still uses the category, so deleting it can ask where that goes. Online only. */
    suspend fun usage(id: String): CategoriesResult<CategoryUsage>

    /**
     * Deletes any category, Securo's own included (0.16.3). [moveTo] takes over its transactions,
     * budgets, recurring entries and rules in the same step; without it Securo refuses a category
     * that's still in use. After a move a sync is requested, so cached rows pick up [moveTo].
     */
    suspend fun deleteCategory(id: String, moveTo: String? = null): CategoriesResult<Unit>

    suspend fun createGroup(draft: CategoryGroupDraft): CategoriesResult<String>

    suspend fun updateGroup(id: String, draft: CategoryGroupDraft): CategoriesResult<Unit>

    suspend fun setGroupHidden(id: String, hidden: Boolean): CategoriesResult<Unit>

    /** Securo refuses system groups. */
    suspend fun deleteGroup(id: String): CategoriesResult<Unit>
}

/**
 * The category transaction fees and taxes are filed under. The app creates it when it's missing
 * and doesn't let it be edited, hidden or deleted, so every fee lands in the same place.
 */
object FeeCategory {
    const val NAME = "Taxes & Fees"
    const val ICON = "receipt"
    const val COLOR = "#64748B"

    fun matches(name: String): Boolean = name.trim().equals(NAME, ignoreCase = true)
}

val Category.isFeeCategory: Boolean get() = FeeCategory.matches(name)
