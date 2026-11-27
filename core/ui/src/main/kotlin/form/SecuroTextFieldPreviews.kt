package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun SecuroTextFieldPreview() {
    SecuroTheme {
        Column(
            Modifier.padding(MaterialTheme.dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)
        ) {
            SecuroTextField(
                value = "Groceries",
                onValueChange = {},
                label = { Text("Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            SecuroTextField(
                value = "12,50",
                onValueChange = {},
                label = { Text("Amount") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                inputTransformation = NoLeadingZeros,
                modifier = Modifier.fillMaxWidth(),
            )
            SecuroTextField(
                value = "secret",
                onValueChange = {},
                label = { Text("Password") },
                singleLine = true,
                passwordVisible = false,
                modifier = Modifier.fillMaxWidth()
            )
            SecuroFilledTextField(
                value = "",
                onValueChange = {},
                placeholder = { Text("Search") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
