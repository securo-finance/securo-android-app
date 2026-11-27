package com.usesecuro.feature.settings.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

/** Library name, version and license, standing in for the generated AboutLibraries list. */
private val PreviewLibraries = listOf(
    Triple("Jetpack Compose", "1.10.0", "Apache License 2.0"),
    Triple("Hilt", "2.60.1", "Apache License 2.0"),
    Triple("Room", "2.8.5", "Apache License 2.0"),
    Triple("SQLCipher for Android", "4.10.0", "BSD 3-Clause"),
    Triple("OkHttp", "5.3.0", "Apache License 2.0"),
    Triple("Coil", "3.3.0", "Apache License 2.0"),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun LicensesScreenPreview() {
    SecuroTheme {
        LicensesScreen(
            onBack = {},
            content = { modifier ->
                LazyColumn(modifier) {
                    items(PreviewLibraries, key = { it.first }) { (name, version, license) ->
                        ListItem(supportingContent = { Text("$version · $license") }) { Text(name) }
                        HorizontalDivider()
                    }
                }
            },
        )
    }
}

@PreviewLightDark
@Composable
private fun LicensesScreenEmptyPreview() {
    SecuroTheme { LicensesScreen(onBack = {}, content = {}) }
}
