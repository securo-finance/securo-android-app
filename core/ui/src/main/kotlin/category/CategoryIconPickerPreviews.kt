package com.usesecuro.core.ui.category

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun CategoryIconFieldPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            CategoryIconField(
                icon = "shopping-cart",
                color = "#22C55E",
                onSelect = {},
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun CategoryIconFieldEmojiPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            CategoryIconField(
                icon = "🏠",
                color = "#F59E0B",
                onSelect = {},
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun CategoryIconScreenPreview() {
    SecuroTheme {
        CategoryIconScreen(selected = "shopping-cart", color = "#22C55E", onSelect = {}, onDismiss = {})
    }
}

@PreviewLightDark
@Composable
private fun CategoryIconScreenEmojiPreview() {
    SecuroTheme {
        CategoryIconScreen(selected = "🏠", color = "#F59E0B", onSelect = {}, onDismiss = {})
    }
}
