package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar

@PreviewLightDark
@Composable
private fun SheetSelectFieldPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            SheetSelectField(
                label = "Group",
                options = listOf(
                    SheetOption("none", "No group"),
                    SheetOption("food", "Food and drink") { CategoryAvatar(icon = "utensils-crossed", color = "#F59E0B", size = dims.avatar.tiny) },
                    SheetOption("home", "Home", onEdit = {}) { CategoryAvatar(icon = "house", color = "#8B5CF6", size = dims.avatar.tiny) },
                ),
                selectedId = "food",
                onSelect = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun SheetOptionsListSearchPreview() {
    SecuroTheme {
        Surface {
            SheetOptionsList(
                label = "Payee",
                options = listOf(SheetOption("none", "No payee"), SheetOption("acme", "Acme Market"), SheetOption("bob", "Bob")),
                selectedId = "none",
                onSelect = {},
                searchHint = "Search payees",
                create = CreateFromSearch(CreateStatus(), onCreate = {}),
                initialQuery = "Acme",
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun CreateRowPreview() {
    SecuroTheme {
        Surface {
            Column {
                CreateRow("Gym", CreateFromSearch(CreateStatus(), onCreate = {}))
                CreateRow("Gym", CreateFromSearch(CreateStatus(isCreating = true), onCreate = {}))
                CreateRow("Gym", CreateFromSearch(CreateStatus(failure = CreateFailure.OFFLINE), onCreate = {}))
            }
        }
    }
}
