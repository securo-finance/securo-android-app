package com.usesecuro.feature.settings.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.res.stringResource

/**
 * Preferences › Security: fingerprint, password, two-step verification and account security. The
 * screen runs the identity check (spec AUTH-3) before the changes that need it.
 */
internal fun LazyListScope.securitySection(
    uiState: SettingsUiState,
    onFingerprint: (Boolean) -> Unit,
    onChangePassword: () -> Unit,
    onOpenTwoFactor: () -> Unit,
    onOpenAccountSecurity: () -> Unit,
) {
    item {
        SwitchRow(
            title = R.string.feature_settings_ui_fingerprint,
            subtitle = when {
                !uiState.fingerprintAvailable && !uiState.fingerprintEnabled -> R.string.feature_settings_ui_fingerprint_unavailable
                uiState.user?.isTwoFactorEnabled == true -> R.string.feature_settings_ui_fingerprint_body_two_factor
                else -> R.string.feature_settings_ui_fingerprint_body
            },
            checked = uiState.fingerprintEnabled,
            enabled = (uiState.fingerprintAvailable || uiState.fingerprintEnabled) && !uiState.isWorking,
            onCheckedChange = onFingerprint,
        )
    }
    item {
        ActionRow(R.string.feature_settings_ui_change_password, enabled = !uiState.isWorking, onClick = onChangePassword)
    }
    uiState.user?.let { user ->
        item {
            val status =
                if (user.isTwoFactorEnabled) R.string.feature_settings_ui_two_factor_on else R.string.feature_settings_ui_two_factor_off
            ActionRow(R.string.feature_settings_ui_two_factor, subtitle = stringResource(status), onClick = onOpenTwoFactor)
        }
        // A change of login address waiting for an answer shows here too, not only in the app's prompt.
        item {
            ActionRow(
                R.string.feature_settings_ui_security_title,
                subtitle = user.pendingEmail?.let { stringResource(R.string.feature_settings_ui_email_change_title) }
                    ?: stringResource(R.string.feature_settings_ui_security_summary),
                onClick = onOpenAccountSecurity,
            )
        }
    }
}
