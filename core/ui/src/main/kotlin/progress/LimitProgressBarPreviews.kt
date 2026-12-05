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
private fun LimitProgressBarPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val bar = Modifier
                .fillMaxWidth()
                .height(dims.bar.regular)
            Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                LimitProgressBar(fraction = 0.45f, modifier = bar)
                LimitProgressBar(fraction = 0.45f, modifier = bar, projectedFraction = 0.7f)
                LimitProgressBar(fraction = 0.85f, modifier = bar)
                LimitProgressBar(fraction = 1.1f, modifier = bar)
                LimitProgressBar(fraction = 0.45f, modifier = bar, paceFraction = 0.6f)
            }
        }
    }
}

/** Right-to-left (Hebrew): every fill starts from the right edge. */
@PreviewLightDark
@Composable
private fun LimitProgressBarRtlPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val bar = Modifier
                .fillMaxWidth()
                .height(dims.bar.regular)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                    LimitProgressBar(fraction = 0.45f, modifier = bar, projectedFraction = 0.7f)
                    LimitProgressBar(fraction = 0.85f, modifier = bar)
                }
            }
        }
    }
}
