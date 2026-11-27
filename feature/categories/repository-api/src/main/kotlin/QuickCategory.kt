package com.usesecuro.feature.categories.repositoryapi

/**
 * A category created from a picker's search (Securo 0.16.2): only the name is typed, so it gets
 * the web's defaults, a question-mark icon in indigo, no group and no flags. It can be edited
 * later in Setup › Categories.
 */
object QuickCategory {
    const val ICON = "circle-help"
    const val COLOR = "#6366F1"
}

/** Creates [name] as a [QuickCategory] (online only) and returns it, as the cache will have it. */
suspend fun CategoriesRepository.createNamed(name: String): CategoriesResult<Category> {
    val trimmed = name.trim()
    return when (val result = createCategory(CategoryDraft(name = trimmed, icon = QuickCategory.ICON, color = QuickCategory.COLOR, groupId = null))) {
        is CategoriesResult.Success -> CategoriesResult.Success(
            Category(
                id = result.value,
                name = trimmed,
                icon = QuickCategory.ICON,
                color = QuickCategory.COLOR,
                groupId = null,
                isSystem = false,
                isHidden = false,
                treatAsTransfer = false,
                isIgnored = false,
            ),
        )
        is CategoriesResult.Failure -> result
    }
}
