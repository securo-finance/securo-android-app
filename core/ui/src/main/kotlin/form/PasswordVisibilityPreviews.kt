package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun PasswordVisibilityButtonPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                SecuroTextField(
                    value = "correct horse",
                    onValueChange = {},
                    label = { Text("Password") },
                    singleLine = true,
                    passwordVisible = false,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = { PasswordVisibilityButton(visible = false, onToggle = {}) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row {
                    PasswordVisibilityButton(visible = true, onToggle = {})
                    PasswordVisibilityButton(visible = false, onToggle = {}, enabled = false)
                }
            }
        }
    }
}
