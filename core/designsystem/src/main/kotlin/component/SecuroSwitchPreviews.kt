package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
private fun SecuroSwitchPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                SecuroSwitch(checked = false, onCheckedChange = {})
                SecuroSwitch(checked = true, onCheckedChange = {})
                SecuroSwitch(checked = false, onCheckedChange = {}, enabled = false)
                SecuroSwitch(checked = true, onCheckedChange = {}, enabled = false)
            }
        }
    }
}
