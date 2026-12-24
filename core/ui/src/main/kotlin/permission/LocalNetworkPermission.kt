package com.usesecuro.core.ui.permission

import android.Manifest
import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/**
 * The permission to reach a server on the local network. Ask with
 * [PermissionState.explainAndRequest], and only when the server needs it (`LocalNetworkAccess` in
 * `:core:connectivity`): Android's own prompt speaks of "nearby devices", which says nothing about
 * a server.
 */
@SuppressLint("InlinedApi") // Only asked for from Android 17, where it exists.
@Composable
fun rememberLocalNetworkPermission(onResult: (granted: Boolean) -> Unit = {}): PermissionState =
    rememberPermissionState(Manifest.permission.ACCESS_LOCAL_NETWORK, onResult)

/** [PermissionDialogs] with why a server on the local network needs [state]. */
@Composable
fun LocalNetworkPermissionDialogs(state: PermissionState) {
    PermissionDialogs(
        state = state,
        title = stringResource(R.string.core_ui_local_network_title),
        rationale = stringResource(R.string.core_ui_local_network_rationale),
    )
}

@SuppressLint("InlinedApi")
@PreviewLightDark
@Composable
private fun LocalNetworkPermissionDialogsPreview() {
    val state = PermissionState(Manifest.permission.ACCESS_LOCAL_NETWORK, PermissionStatus.NOT_ASKED, onRequest = {})
    state.explainAndRequest()
    SecuroTheme { LocalNetworkPermissionDialogs(state) }
}
