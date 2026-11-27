package com.usesecuro.feature.categories.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.categories.navigation.CategoriesKey
import com.usesecuro.feature.categories.navigation.CategoryEditorKey
import com.usesecuro.feature.categories.ui.CategoriesRoute
import com.usesecuro.feature.categories.ui.editor.CategoryEditorRoute

/**
 * Registers the category screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.categoriesEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<CategoriesKey> {
        CategoriesRoute(onNavigate = navigate, onBack = back)
    }
    entry<CategoryEditorKey> { key ->
        CategoryEditorRoute(categoryId = key.categoryId, groupId = key.groupId, onDone = back, onBack = back)
    }
}
