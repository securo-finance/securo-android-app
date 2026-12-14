package com.usesecuro.feature.onboarding.ui.component

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.form.rememberAutoFocus
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.onboarding.ui.OnboardingAction
import com.usesecuro.feature.onboarding.ui.OnboardingUiState
import com.usesecuro.feature.onboarding.ui.R

/**
 * The account is open and the one thing left is the password. When the site handed back the link,
 * it is chosen right here and signs in; otherwise it is set from the e-mail.
 */
@Composable
internal fun AccountReadyStep(
    state: OnboardingUiState.AccountReady,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.choosesPassword -> FirstPasswordStep(state, onAction, modifier)
        state.passwordLinkLost -> SignInFirstStep(state, onAction, modifier)
        else -> PasswordByEmailStep(state, onAction, modifier)
    }
}

/**
 * One field, not two: the eye button shows what was typed, which checks it better than typing it
 * twice, and the password manager is offered to save it as a new password.
 */
@Composable
private fun FirstPasswordStep(
    state: OnboardingUiState.AccountReady,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val enabled = !state.isConnecting
    val focusRequester = rememberAutoFocus()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(dims.avatar.huge)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        StepHeader(
            title = stringResource(R.string.feature_onboarding_ui_ready_password_title),
            body = stringResource(R.string.feature_onboarding_ui_ready_password_body, state.email),
        )
        var passwordVisible by rememberSaveable { mutableStateOf(false) }
        SecuroTextField(
            value = state.password,
            onValueChange = { onAction(OnboardingAction.FirstPasswordChanged(it)) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_setup_password)) },
            isError = state.passwordTooShort,
            supportingText = { Text(stringResource(R.string.feature_onboarding_ui_setup_password_hint)) },
            singleLine = true,
            enabled = enabled,
            passwordVisible = passwordVisible,
            trailingIcon = {
                PasswordVisibilityButton(passwordVisible, onToggle = { passwordVisible = !passwordVisible }, enabled = enabled)
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onAction(OnboardingAction.SetFirstPassword) }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .semantics { contentType = ContentType.NewPassword },
        )
        Button(
            onClick = { onAction(OnboardingAction.SetFirstPassword) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_onboarding_ui_ready_password_submit))
        }
    }
}

/** The link went by e-mail: the first button opens the e-mail app and signing in waits below it. */
@Composable
private fun PasswordByEmailStep(
    state: OnboardingUiState.AccountReady,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val context = LocalContext.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // An icon in a filled circle, not a badge: nothing to read, only the sign that mail went out.
        Box(
            modifier = Modifier
                .size(dims.avatar.huge)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MarkEmailRead,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        StepHeader(
            title = stringResource(R.string.feature_onboarding_ui_ready_title),
            body = stringResource(R.string.feature_onboarding_ui_ready_body, state.email),
        )
        Button(
            onClick = {
                try {
                    context.startActivity(
                        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } catch (_: ActivityNotFoundException) {
                    // No e-mail app: the link opens wherever they read mail; signing in stays below.
                }
            },
            enabled = !state.isConnecting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_onboarding_ui_ready_open_email))
        }
        TextButton(
            onClick = { onAction(OnboardingAction.SignInToDefaultServer) },
            enabled = !state.isConnecting,
        ) {
            Text(stringResource(R.string.feature_onboarding_ui_ready_sign_in))
        }
    }
}

/**
 * The account is open but the link to choose a password was lost on the way and no e-mail went out.
 * Promising an e-mail here would leave the person waiting for nothing: signing in is the one action,
 * and the body names the sign-in screen's own "forgot password" button for those without a password.
 */
@Composable
private fun SignInFirstStep(
    state: OnboardingUiState.AccountReady,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(dims.avatar.huge)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        StepHeader(
            title = stringResource(R.string.feature_onboarding_ui_ready_title),
            body = stringResource(R.string.feature_onboarding_ui_ready_link_lost_body, state.email),
        )
        Button(
            onClick = { onAction(OnboardingAction.SignInToDefaultServer) },
            enabled = !state.isConnecting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_onboarding_ui_welcome_sign_in))
        }
    }
}

@PreviewLightDark
@Composable
private fun SignInFirstStepPreview() {
    SecuroTheme {
        Surface {
            AccountReadyStep(
                OnboardingUiState.AccountReady(email = "alex@example.com", passwordLinkLost = true),
                onAction = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun FirstPasswordStepPreview() {
    SecuroTheme {
        Surface {
            AccountReadyStep(
                OnboardingUiState.AccountReady(email = "alex@example.com", firstAccessToken = "token"),
                onAction = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun AccountReadyStepPreview() {
    SecuroTheme {
        Surface {
            AccountReadyStep(OnboardingUiState.AccountReady(email = "alex@example.com"), onAction = {})
        }
    }
}
