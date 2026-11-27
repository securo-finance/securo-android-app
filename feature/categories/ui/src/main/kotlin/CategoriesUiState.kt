package com.usesecuro.feature.categories.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup

internal data class CategoriesUiState(
    /** `null` until the cache is read. */
    val sections: List<CategorySection>? = null,
    val groups: List<CategoryGroup> = emptyList(),
    val showHidden: Boolean = false,
    /** Whether any category or group is hidden: "Show hidden" is offered only then (or while on). */
    val hasHidden: Boolean = false,
    /** Preferences' "Lock the Taxes & Fees category": while on, that category can't be opened. */
    val lockFeeCategory: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSaving: Boolean = false,
    val error: CategoriesError? = null,
    val errorDetail: String? = null,
)

/** A group and its categories, or the ungrouped ones ([group] `null`). */
@Immutable
internal data class CategorySection(val group: CategoryGroup?, val categories: List<Category>)

/**
 * The web's layout: groups in their order, each with its categories, then ungrouped ones. Hidden
 * groups and categories only show on request.
 */
internal fun buildSections(
    categories: List<Category>,
    groups: List<CategoryGroup>,
    showHidden: Boolean
): List<CategorySection> {
    val visible = categories.filter { showHidden || !it.isHidden }
    val shownGroups = groups.filter { showHidden || !it.isHidden }
    val known = groups.map { it.id }.toSet()
    val grouped = shownGroups.map { group ->
        CategorySection(
            group,
            visible.filter { it.groupId == group.id })
    }
    val loose = visible.filter { it.groupId == null || it.groupId !in known }
    return grouped + if (loose.isEmpty()) emptyList() else listOf(CategorySection(null, loose))
}
