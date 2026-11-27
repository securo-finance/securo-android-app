package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun SecuroFabPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
            ) {
                SecuroExtendedFab(onClick = {}, text = "Add account")
                SecuroExtendedFab(
                    onClick = {},
                    text = "Add",
                )
                SecuroFab(onClick = {}) { iconModifier ->
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = iconModifier)
                }
            }
        }
    }
}
