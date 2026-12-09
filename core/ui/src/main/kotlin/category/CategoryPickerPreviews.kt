package com.usesecuro.core.ui.category

import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

private val SampleCategories = listOf(
    CategoryOption(
        id = "groceries",
        name = "Groceries",
        color = "#22C55E",
        groupName = "Food",
        icon = "shopping-cart"
    ),
    CategoryOption(
        id = "coffee",
        name = "Coffee",
        color = "#F59E0B",
        groupName = "Food",
        icon = "coffee"
    ),
    CategoryOption(
        id = "fuel",
        name = "Fuel",
        color = "#3B82F6",
        groupName = "Transport",
        icon = "fuel"
    ),
    CategoryOption(id = "rent", name = "Rent", color = "#8B5CF6", icon = "house"),
)

@PreviewLightDark
@Composable
private fun CategoryPickerPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                CategoryPicker(
                    selectedId = "groceries",
                    options = SampleCategories,
                    onSelect = {},
                    label = "Category",
                    searchHint = "Search categories",
                    emptyText = "No categories",
                    modifier = Modifier.fillMaxWidth(),
                )
                CategoryPicker(
                    selectedId = null,
                    options = SampleCategories,
                    onSelect = {},
                    label = "Category",
                    searchHint = "Search categories",
                    emptyText = "No categories",
                    modifier = Modifier.fillMaxWidth(),
                    isError = true,
                    supportingText = { Text("Pick a category") },
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun CategoryAvatarPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Row(
                Modifier.padding(dims.spacing.l),
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                SampleCategories.forEach { category ->
                    CategoryAvatar(
                        category.icon,
                        category.color
                    )
                }
                CategoryAvatar(icon = "unknown-icon", color = "#64748B", size = dims.avatar.xxl)
                CategoryAvatar(icon = "🏠", color = "#F59E0B")
                CategoryAvatar(icon = "🎉", color = "#8B5CF6", size = dims.avatar.xxl)
                TransferAvatar()
                TintedAvatar(Icons.Rounded.Flag, Color(0xFF10B981))
                CategoryTile(Color(0xFFEAB308), dims.avatar.medium) { glyph ->
                    Text("A", color = glyph)
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun CategoryListScreenPreview() {
    SecuroTheme {
        CategoryListScreen(
            selectedId = null,
            options = SampleCategories,
            onSelect = {},
            onDismiss = {},
            searchHint = "Search categories",
            emptyText = "No category matches",
            allLabel = "All categories",
        )
    }
}
