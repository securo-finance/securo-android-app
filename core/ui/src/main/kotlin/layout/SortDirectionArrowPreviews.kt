package com.usesecuro.core.ui.layout

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SortDirectionArrowPreview() {
    SecuroTheme {
        Surface {
            Row {
                SortDirectionArrow(ascending = true)
                SortDirectionArrow(ascending = false)
            }
        }
    }
}
