package com.usesecuro.securoapp.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.permission.LocalNetworkPermissionDialogs
import com.usesecuro.core.ui.permission.rememberLocalNetworkPermission
import com.usesecuro.securoapp.R
import com.usesecuro.core.ui.R as CoreUiR

/** Why the app isn't talking to the server, across the top; with [onAllow] it can be solved from there. */
internal data class TopBanner(@StringRes val text: Int, val onAllow: (() -> Unit)? = null)

/**
 * The banner for a server on the local network that Android keeps the app from reaching, or `null`.
 * Its button explains the permission and asks for it; the dialogs show from here.
 */
@Composable
internal fun rememberLocalNetworkNotice(viewModel: LocalNetworkViewModel = hiltViewModel()): TopBanner? {
    val isBlocked by viewModel.isBlocked.collectAsStateWithLifecycle()
    val permission = rememberLocalNetworkPermission()
    // Allowed in the system prompt, or in Settings and back.
    LaunchedEffect(isBlocked, permission.isGranted) {
        if (isBlocked && permission.isGranted) viewModel.onAllowed()
    }
    if (!isBlocked) return null
    LocalNetworkPermissionDialogs(permission)
    return TopBanner(CoreUiR.string.core_ui_local_network_needed, permission::explainAndRequest)
}

@Composable
internal fun TopBannerBar(banner: TopBanner, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val content = MaterialTheme.colorScheme.onErrorContainer
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .statusBarsPadding()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Text(
            text = stringResource(banner.text),
            style = MaterialTheme.typography.labelLarge,
            color = content,
            modifier = Modifier.weight(1f),
        )
        if (banner.onAllow != null) {
            TextButton(onClick = banner.onAllow, colors = ButtonDefaults.textButtonColors(contentColor = content)) {
                Text(stringResource(CoreUiR.string.core_ui_permission_allow))
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun TopBannerOfflinePreview() {
    SecuroTheme { TopBannerBar(TopBanner(R.string.app_offline_banner)) }
}

@PreviewLightDark
@Composable
private fun TopBannerLocalNetworkPreview() {
    SecuroTheme { TopBannerBar(TopBanner(CoreUiR.string.core_ui_local_network_needed, onAllow = {})) }
}
