package com.usesecuro.feature.categories.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the categories list. Other features navigate here with this key. */
@Serializable
data object CategoriesKey : NavKey

/** Opens the category form: a new category when [categoryId] is `null`, optionally in group [groupId]. */
@Serializable
data class CategoryEditorKey(val categoryId: String? = null, val groupId: String? = null) : NavKey
