package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SecuroCardPreview() {
    SecuroTheme {
        SecuroCard(Modifier.padding(16.dp)) {
            Text("Details", Modifier.padding(16.dp))
        }
    }
}
