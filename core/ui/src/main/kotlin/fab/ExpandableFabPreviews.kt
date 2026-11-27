package com.usesecuro.core.ui.fab

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun ExpandableFabPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ExpandableFab(
                actions = listOf(
                    FabAction(Icons.Rounded.Add, "Quick transaction") {},
                    FabAction(Icons.Rounded.AutoAwesome, "Open AI chat") {},
                ),
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
    }
}
