package com.usesecuro.feature.onboarding.ui.component

import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.ui.OnboardingAction
import com.usesecuro.feature.onboarding.ui.OnboardingFailure
import com.usesecuro.feature.onboarding.ui.R

/**
 * Why the server can't be used, shown over the server step. Back, a tap outside and "Try again"
 * all close it and leave the address in the field for editing.
 */
@Composable
internal fun FailureDialog(
    failure: OnboardingFailure,
    onAction: (OnboardingAction) -> Unit,
) {
    val context = LocalContext.current
    val (title, body) = failure.messages()
    val untrusted = (failure as? OnboardingFailure.Connection)?.error == ConnectionError.UNTRUSTED_CERTIFICATE

    SecuroAlertDialog(
        title = stringResource(title),
        text = stringResource(body),
        confirmText = stringResource(R.string.feature_onboarding_ui_try_again),
        onConfirm = { onAction(OnboardingAction.Retry) },
        onDismiss = { onAction(OnboardingAction.Retry) },
        // Self-signed servers work once their CA is installed in Android.
        dismissText = if (untrusted) stringResource(R.string.feature_onboarding_ui_open_security_settings) else null,
        onDismissClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        },
    )
}

private fun OnboardingFailure.messages(): Pair<Int, Int> = when (this) {
    OnboardingFailure.NotSecuro ->
        R.string.feature_onboarding_ui_error_not_securo_title to R.string.feature_onboarding_ui_error_not_securo_body
    OnboardingFailure.HostedUnavailable ->
        R.string.feature_onboarding_ui_error_hosted_title to R.string.feature_onboarding_ui_error_hosted_body
    OnboardingFailure.LocalAuthDisabled ->
        R.string.feature_onboarding_ui_error_sso_only_title to R.string.feature_onboarding_ui_error_sso_only_body
    is OnboardingFailure.Connection -> when (error) {
        ConnectionError.UNKNOWN_HOST ->
            R.string.feature_onboarding_ui_error_unreachable_title to R.string.feature_onboarding_ui_error_unknown_host
        ConnectionError.UNREACHABLE ->
            R.string.feature_onboarding_ui_error_unreachable_title to R.string.feature_onboarding_ui_error_unreachable
        ConnectionError.TIMEOUT ->
            R.string.feature_onboarding_ui_error_unreachable_title to R.string.feature_onboarding_ui_error_timeout
        ConnectionError.LOCAL_NETWORK_PERMISSION ->
            R.string.feature_onboarding_ui_error_unreachable_title to R.string.feature_onboarding_ui_error_local_network
        ConnectionError.UNTRUSTED_CERTIFICATE ->
            R.string.feature_onboarding_ui_error_untrusted_title to R.string.feature_onboarding_ui_error_untrusted
        ConnectionError.HOSTNAME_MISMATCH ->
            R.string.feature_onboarding_ui_error_tls_title to R.string.feature_onboarding_ui_error_hostname
        ConnectionError.TLS_HANDSHAKE ->
            R.string.feature_onboarding_ui_error_tls_title to R.string.feature_onboarding_ui_error_tls
        ConnectionError.CLIENT_CERTIFICATE_REQUIRED ->
            R.string.feature_onboarding_ui_error_client_cert_title to R.string.feature_onboarding_ui_error_client_cert
        ConnectionError.SERVER_ERROR ->
            R.string.feature_onboarding_ui_error_server_title to R.string.feature_onboarding_ui_error_server
    }
}

@Preview
@Composable
private fun FailureDialogPreview() {
    SecuroTheme {
        FailureDialog(failure = OnboardingFailure.Connection(ConnectionError.UNTRUSTED_CERTIFICATE), onAction = {})
    }
}
