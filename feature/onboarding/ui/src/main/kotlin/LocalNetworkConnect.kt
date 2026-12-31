package com.usesecuro.feature.onboarding.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R as CoreUiR
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.permission.PermissionStatus
import com.usesecuro.core.ui.permission.rememberPermissionState
import com.usesecuro.feature.onboarding.repositoryapi.requiresLocalNetworkPermission

/** Android 17. Older releases allow local-network TCP with the internet permission alone. */
internal const val LOCAL_NETWORK_PERMISSION_API = 37

/**
 * Runtime permission added in Android 17. The literal sits next to [rememberPermissionState]:
 * that is how the project checks a dangerous permission is actually requested.
 */
private const val ACCESS_LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

internal enum class LocalNetworkConnectDecision {
    /** Public host, permission already granted, or this Android does not enforce it. */
    PROCEED,

    /** Explain, then show the system dialog. */
    ASK,

    /** The user already said no. Show the error and do not ask again. */
    BLOCKED,
}

internal fun localNetworkConnectDecision(
    input: String,
    sdkInt: Int,
    permissionGranted: Boolean,
    alreadyDeclined: Boolean,
): LocalNetworkConnectDecision {
    if (sdkInt < LOCAL_NETWORK_PERMISSION_API) return LocalNetworkConnectDecision.PROCEED
    if (!requiresLocalNetworkPermission(input)) return LocalNetworkConnectDecision.PROCEED
    if (permissionGranted) return LocalNetworkConnectDecision.PROCEED
    if (alreadyDeclined) return LocalNetworkConnectDecision.BLOCKED
    return LocalNetworkConnectDecision.ASK
}

internal data class LocalNetworkConnectController(
    val explain: Boolean,
    val onConnect: (String) -> Unit,
    val onConfirm: () -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * Gates Connect on Android 17 when the address is on the local network: a short explanation,
 * then the system dialog. A refusal is remembered for this onboarding visit so the dialog is
 * not shown again; changing server starts a new visit and can ask for the new address.
 */
@Composable
internal fun rememberLocalNetworkConnectController(
    onProceed: () -> Unit,
    onDenied: () -> Unit,
): LocalNetworkConnectController {
    val sdkInt = Build.VERSION.SDK_INT
    var declined by rememberSaveable { mutableStateOf(false) }
    var explain by rememberSaveable { mutableStateOf(false) }
    var requesting by remember { mutableStateOf(false) }
    val proceed by rememberUpdatedState(onProceed)
    val deny by rememberUpdatedState(onDenied)
    val permission = rememberPermissionState(ACCESS_LOCAL_NETWORK_PERMISSION) { granted ->
        requesting = false
        if (granted) {
            proceed()
        } else {
            declined = true
            deny()
        }
    }
    val onConnect: (String) -> Unit = { input ->
        if (!explain && !requesting) {
            when (localNetworkConnectDecision(input, sdkInt, permission.isGranted, declined)) {
                LocalNetworkConnectDecision.PROCEED -> proceed()
                LocalNetworkConnectDecision.ASK -> explain = true
                LocalNetworkConnectDecision.BLOCKED -> deny()
            }
        }
    }
    val onConfirm: () -> Unit = {
        explain = false
        when {
            permission.isGranted -> proceed()
            permission.status == PermissionStatus.NOT_ASKED -> {
                requesting = true
                permission.request()
            }
            else -> {
                declined = true
                deny()
            }
        }
    }
    val onDismiss: () -> Unit = {
        explain = false
        declined = true
        deny()
    }
    return LocalNetworkConnectController(explain, onConnect, onConfirm, onDismiss)
}

@Composable
internal fun LocalNetworkPermissionDialog(
    visible: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    SecuroAlertDialog(
        title = stringResource(R.string.feature_onboarding_ui_error_unreachable_title),
        text = stringResource(R.string.feature_onboarding_ui_error_local_network),
        confirmText = stringResource(CoreUiR.string.core_ui_permission_allow),
        dismissText = stringResource(CoreUiR.string.core_ui_permission_not_now),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        onDismissClick = onDismiss,
    )
}

@PreviewLightDark
@Composable
private fun LocalNetworkPermissionDialogPreview() {
    SecuroTheme {
        LocalNetworkPermissionDialog(visible = true, onConfirm = {}, onDismiss = {})
    }
}
