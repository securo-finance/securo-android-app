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
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import kotlinx.datetime.LocalDate

private val SampleDate = LocalDate(2026, 9, 15)

private val SampleAccountTypes = listOf(
    DropdownOption("checking", "Checking"),
    DropdownOption("savings", "Savings"),
    DropdownOption("credit", "Credit card"),
)

@PreviewLightDark
@Composable
private fun DropdownFieldPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                DropdownField(
                    label = "Account type",
                    selectedId = "checking",
                    options = SampleAccountTypes,
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownField(
                    label = "Account type",
                    selectedId = null,
                    options = SampleAccountTypes,
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                    isError = true,
                    supportingText = { Text("Choose a type") },
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun DatePickerFieldPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                DatePickerField(label = "Date", value = SampleDate, onChange = {}, modifier = Modifier.fillMaxWidth())
                DatePickerField(label = "End date", value = SampleDate, onChange = {}, modifier = Modifier.fillMaxWidth(), onClear = {})
                DatePickerField(label = "Start date", value = null, onChange = {}, modifier = Modifier.fillMaxWidth(), enabled = false)
            }
        }
    }
}
