package com.usesecuro.core.ui.permission

import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/** Where a runtime permission stands. */
enum class PermissionStatus {
    GRANTED,

    /** Not asked yet in this screen (or the answer isn't known). */
    NOT_ASKED,

    /** Refused once: Android lets the app explain why and ask again. */
    DENIED,

    /** Refused for good ("Don't ask again", or refused twice): only Settings can grant it now. */
    PERMANENTLY_DENIED,
}

/** A runtime permission and what to do next; from [rememberPermissionState]. */
@Stable
class PermissionState internal constructor(
    val permission: String,
    status: PermissionStatus,
    private val onRequest: () -> Unit,
) {
    var status: PermissionStatus by mutableStateOf(status)
        internal set

    /** Whether the reason dialog or the Settings dialog should show (see [PermissionDialogs]). */
    var showDialog: Boolean by mutableStateOf(false)
        internal set

    /** The system prompt is up: the app's own dialogs wait, so the two never show together. */
    internal var isRequesting: Boolean by mutableStateOf(false)

    /** This request came from the app's explanation ("Allow"): a refusal now points to Settings. */
    internal var askedAfterExplaining: Boolean = false

    val isGranted: Boolean get() = status == PermissionStatus.GRANTED

    /**
     * Asks for the permission: the system prompt when it may still show, else the dialog that
     * explains it (refused once) or points to Settings (refused for good).
     */
    fun request() {
        when (status) {
            PermissionStatus.GRANTED -> Unit
            PermissionStatus.NOT_ASKED -> launch(afterExplaining = false)
            PermissionStatus.DENIED, PermissionStatus.PERMANENTLY_DENIED -> showDialog = true
        }
    }

    /**
     * Like [request], but [PermissionDialogs] always explains first: for a permission whose system
     * prompt doesn't say by itself what the app needs it for.
     */
    fun explainAndRequest() {
        if (!isGranted) showDialog = true
    }

    internal fun askAgain() {
        showDialog = false
        launch(afterExplaining = true)
    }

    private fun launch(afterExplaining: Boolean) {
        askedAfterExplaining = afterExplaining
        isRequesting = true
        onRequest()
    }

    fun dismissDialog() {
        showDialog = false
    }
}

/**
 * The state of runtime [permission] (an `android.Manifest.permission` name), kept up to date
 * when the user comes back from Settings. Show [PermissionDialogs] with it, and call
 * [PermissionState.request] from the action that needs the permission.
 */
@Composable
fun rememberPermissionState(
    permission: String,
    onResult: (granted: Boolean) -> Unit = {}
): PermissionState {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var askedOnce by rememberSaveable(permission) { mutableStateOf(false) }
    lateinit var state: PermissionState
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            askedOnce = true
            state.isRequesting = false
            state.status = statusOf(context, activity, permission, askedOnce)
            // Refused again right after the explanation: Android won't ask any more; Settings is the
            // way. A first refusal shows nothing more: the next tap explains (the system prompt and
            // "Open settings" used to show together).
            if (state.status == PermissionStatus.PERMANENTLY_DENIED && state.askedAfterExplaining) state.showDialog =
                true
            onResult(granted)
        }
    state = remember(permission) {
        PermissionState(
            permission,
            statusOf(context, activity, permission, askedOnce)
        ) { launcher.launch(permission) }
    }
    // The user may have changed it in Settings while away.
    LifecycleResumeEffect(permission) {
        state.status = statusOf(context, activity, permission, askedOnce)
        onPauseOrDispose { }
    }
    return state
}

/**
 * The dialogs a refused permission needs: after a first refusal, [rationale] and "Allow"; after a
 * permanent one, [rationale] and "Open settings" (the app's page in the system Settings).
 */
@Composable
fun PermissionDialogs(state: PermissionState, title: String, rationale: String) {
    if (!state.showDialog || state.isRequesting) return
    val context = LocalContext.current
    val permanent = state.status == PermissionStatus.PERMANENTLY_DENIED
    PermissionDialog(
        title = title,
        text = if (permanent) rationale + "\n\n" + stringResource(R.string.core_ui_permission_settings_hint) else rationale,
        confirm = stringResource(if (permanent) R.string.core_ui_permission_open_settings else R.string.core_ui_permission_allow),
        onConfirm = {
            if (permanent) {
                state.dismissDialog()
                context.openAppSettings()
            } else {
                state.askAgain()
            }
        },
        onDismiss = state::dismissDialog,
    )
}

@Composable
private fun PermissionDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    SecuroAlertDialog(
        title = title,
        confirmText = confirm,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        text = text,
        dismissText = stringResource(R.string.core_ui_permission_not_now),
    )
}

private fun statusOf(
    context: Context,
    activity: Activity?,
    permission: String,
    askedOnce: Boolean
): PermissionStatus = when {
    ContextCompat.checkSelfPermission(
        context,
        permission
    ) == PackageManager.PERMISSION_GRANTED -> PermissionStatus.GRANTED

    activity?.shouldShowRequestPermissionRationale(permission) == true -> PermissionStatus.DENIED
    // Not granted, no rationale: never asked yet, or refused for good. Only after asking can it be told apart.
    askedOnce -> PermissionStatus.PERMANENTLY_DENIED
    else -> PermissionStatus.NOT_ASKED
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts(PACKAGE_SCHEME, packageName, null)
        )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private const val PACKAGE_SCHEME = "package"

@Preview
@Composable
private fun PermissionDialogPreview() {
    SecuroTheme {
        PermissionDialog(
            title = "Allow notifications?",
            text = "Securo tells you when a budget reaches 80% and 100%.",
            confirm = "Allow",
            onConfirm = {},
            onDismiss = {},
        )
    }
}
