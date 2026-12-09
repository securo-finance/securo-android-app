package com.usesecuro.core.ui.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SheetMenuPreview() {
    SecuroTheme {
        Surface {
            Column {
                SheetTitle("Groceries")
                SheetItems {
                    SheetAction(Icons.Rounded.Edit, "Edit", onClick = {})
                    SheetAction(Icons.Rounded.Delete, "Delete", onClick = {}, destructive = true)
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SheetChoicePreview() {
    SecuroTheme {
        Surface {
            Column {
                SheetTitle("Sort by", supportingText = "Applies to this list only.")
                SheetItems(Modifier.selectableGroup()) {
                    SheetChoice("Name", selected = true, onClick = {})
                    SheetChoice(
                        "Most used",
                        selected = false,
                        onClick = {},
                        supportingText = "Transactions this year"
                    )
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SheetBodyPreview() {
    SecuroTheme {
        Surface {
            Column {
                SheetTitle(
                    "Filters",
                    action = { TextButton(onClick = {}) { Text("Clear filters") } })
                SheetBody {
                    SheetChipGroup("Status") {
                        FilterChip(selected = true, onClick = {}, label = { Text("Pending only") })
                    }
                }
            }
        }
    }
}
