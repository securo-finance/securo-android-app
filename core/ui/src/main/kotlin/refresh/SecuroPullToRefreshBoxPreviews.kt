package com.usesecuro.core.ui.refresh

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

/** A pull held still at [distanceFraction], for previews. */
@OptIn(ExperimentalMaterial3Api::class)
private class HeldPull(override val distanceFraction: Float) : PullToRefreshState {
    override val isAnimating = false
    override suspend fun animateToThreshold() = Unit
    override suspend fun animateToHidden() = Unit
    override suspend fun snapTo(targetValue: Float) = Unit
}

@OptIn(ExperimentalMaterial3Api::class)
@PreviewLightDark
@Composable
private fun SecuroRefreshIndicatorPreview() {
    SecuroTheme {
        Surface {
            Row(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l),
            ) {
                SecuroRefreshIndicator(HeldPull(PREVIEW_HALF_PULL), isRefreshing = false)
                SecuroRefreshIndicator(HeldPull(1f), isRefreshing = false)
                SecuroRefreshIndicator(HeldPull(1f), isRefreshing = true)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@PreviewLightDark
@Composable
private fun SecuroPullToRefreshBoxPreview() {
    SecuroTheme {
        Surface {
            SecuroPullToRefreshBox(
                isRefreshing = true,
                onRefresh = {},
                modifier = Modifier.fillMaxWidth().height(MaterialTheme.dims.avatar.huge * 2),
                state = HeldPull(1f),
            ) {
                Text("Transactions", Modifier.padding(MaterialTheme.dims.spacing.l))
            }
        }
    }
}

private const val PREVIEW_HALF_PULL = 0.5f
