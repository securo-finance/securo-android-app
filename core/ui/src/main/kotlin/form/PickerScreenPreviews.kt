package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun PickerFieldPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                PickerField(value = "USD — US Dollar", label = "Currency", expanded = false, onOpen = {}, modifier = Modifier.fillMaxWidth())
                PickerField(
                    value = "",
                    label = "Account",
                    expanded = false,
                    onOpen = {},
                    modifier = Modifier.fillMaxWidth(),
                    isError = true,
                    supportingText = { Text("Pick an account") },
                )
                PickerField(value = "Checking", label = "Account", expanded = false, onOpen = {}, modifier = Modifier.fillMaxWidth(), enabled = false)
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SearchFieldPreview() {
    SecuroTheme {
        Surface {
            SearchField(
                query = "coffee",
                onQueryChange = {},
                hint = "Search",
                capitalization = KeyboardCapitalization.None,
            )
            // Also exercise the host-window setup helper (a no-op outside a real Dialog window).
            FullScreenDialogWindow()
        }
    }
}
