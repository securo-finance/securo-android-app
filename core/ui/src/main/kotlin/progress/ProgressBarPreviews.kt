package com.usesecuro.core.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun ProgressBarPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val bar = Modifier
                .fillMaxWidth()
                .height(dims.bar.regular)
            Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                ProgressBar(
                    fraction = 0.3f,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = bar,
                )
                ProgressBar(
                    fraction = 0.75f,
                    color = SecuroTheme.extendedColors.income,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = bar,
                )
            }
        }
    }
}

/** Right-to-left (Hebrew): the fill starts from the right edge. */
@PreviewLightDark
@Composable
private fun ProgressBarRtlPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val bar = Modifier
                .fillMaxWidth()
                .height(dims.bar.regular)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                    ProgressBar(
                        fraction = 0.3f,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = bar,
                    )
                }
            }
        }
    }
}
