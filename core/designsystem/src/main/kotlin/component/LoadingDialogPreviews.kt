package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import kotlin.time.Duration

@PreviewLightDark
@Composable
private fun ContentLoadingProgressIndicatorPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ContentLoadingProgressIndicator(
                isLoading = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dims.skeleton.cardMedium),
                minDelayDuration = Duration.ZERO,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun ContentLoadingProgressIndicatorDialogPreview() {
    SecuroTheme {
        ContentLoadingProgressIndicator(
            isLoading = true,
            minDelayDuration = Duration.ZERO,
            showLoadingDialog = true,
            text = "Syncing…",
        )
    }
}
