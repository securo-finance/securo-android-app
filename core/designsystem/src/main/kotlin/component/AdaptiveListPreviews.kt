package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun ListItemContainerPreview() {
    SecuroTheme {
        Surface {
            Column {
                ListItemContainer(asCard = false) {
                    Text("A row in a list", Modifier.padding(MaterialTheme.dims.spacing.l))
                    HorizontalDivider()
                }
                ListItemContainer(asCard = true) {
                    Text(
                        "A card in a two-column grid",
                        Modifier.padding(MaterialTheme.dims.spacing.l)
                    )
                }
            }
        }
    }
}
