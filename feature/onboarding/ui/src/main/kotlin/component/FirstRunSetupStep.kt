package com.usesecuro.feature.onboarding.ui.component

import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.common.account.AccountRules
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlParseResult
import com.usesecuro.feature.onboarding.ui.AdminForm
import com.usesecuro.feature.onboarding.ui.AdminFormError
import com.usesecuro.feature.onboarding.ui.OnboardingAction
import com.usesecuro.feature.onboarding.ui.OnboardingUiState
import com.usesecuro.feature.onboarding.ui.R

@Composable
internal fun FirstRunSetupStep(
    state: OnboardingUiState.FirstRunSetup,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val form = state.form
    val onFormChange: (AdminForm) -> Unit = { onAction(OnboardingAction.AdminFormChanged(it)) }
    val enabled = !state.isSubmitting

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l)
    ) {
        StepHeader(
            title = stringResource(R.string.feature_onboarding_ui_setup_title),
            body = stringResource(R.string.feature_onboarding_ui_setup_body),
        )

        val autoFocus = rememberAutoFocus()
        SecuroTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it)) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_setup_name)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.focusRequester(autoFocus)
                .fillMaxWidth()
                .semantics { contentType = ContentType.PersonFullName },
        )
        SecuroTextField(
            value = form.email,
            onValueChange = { onFormChange(form.copy(email = it)) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_setup_email)) },
            isError = AdminFormError.INVALID_EMAIL in state.errors,
            supportingText = errorText(
                AdminFormError.INVALID_EMAIL in state.errors,
                R.string.feature_onboarding_ui_setup_error_email
            ),
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentType = ContentType.EmailAddress },
        )
        var passwordVisible by rememberSaveable { mutableStateOf(false) }
        SecuroTextField(
            value = form.password,
            onValueChange = { onFormChange(form.copy(password = it)) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_setup_password)) },
            isError = AdminFormError.PASSWORD_TOO_SHORT in state.errors,
            supportingText = {
                Text(stringResource(R.string.feature_onboarding_ui_setup_password_hint))
            },
            singleLine = true,
            enabled = enabled,
            passwordVisible = passwordVisible,
            trailingIcon = {
                PasswordVisibilityButton(
                    passwordVisible,
                    onToggle = { passwordVisible = !passwordVisible },
                    enabled = enabled
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentType = ContentType.NewPassword },
        )
        var confirmVisible by rememberSaveable { mutableStateOf(false) }
        SecuroTextField(
            value = form.confirmPassword,
            onValueChange = { onFormChange(form.copy(confirmPassword = it)) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_setup_confirm_password)) },
            isError = AdminFormError.PASSWORDS_DIFFER in state.errors,
            supportingText = errorText(
                AdminFormError.PASSWORDS_DIFFER in state.errors,
                R.string.feature_onboarding_ui_setup_error_password_mismatch,
            ),
            singleLine = true,
            enabled = enabled,
            passwordVisible = confirmVisible,
            trailingIcon = {
                PasswordVisibilityButton(
                    confirmVisible,
                    onToggle = { confirmVisible = !confirmVisible },
                    enabled = enabled
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentType = ContentType.NewPassword },
        )
        SecuroTextField(
            value = form.currency,
            onValueChange = {
                onFormChange(
                    form.copy(
                        currency = it.take(AccountRules.CURRENCY_CODE_LENGTH).uppercase()
                    )
                )
            },
            label = { Text(stringResource(R.string.feature_onboarding_ui_setup_currency)) },
            isError = AdminFormError.INVALID_CURRENCY in state.errors,
            supportingText = {
                Text(
                    stringResource(
                        if (AdminFormError.INVALID_CURRENCY in state.errors) {
                            R.string.feature_onboarding_ui_setup_error_currency
                        } else {
                            R.string.feature_onboarding_ui_setup_currency_hint
                        },
                    ),
                )
            },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.serverMessage != null) {
            Text(
                text = state.serverMessage.ifEmpty { stringResource(R.string.feature_onboarding_ui_setup_rejected) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Button(
            onClick = { onAction(OnboardingAction.CreateAdmin) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.isSubmitting) {
                CircularProgressIndicator(
                    strokeWidth = dims.progress.stroke,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(dims.icon.medium),
                )
            } else {
                Text(stringResource(R.string.feature_onboarding_ui_setup_submit))
            }
        }
    }
}

private fun errorText(show: Boolean, message: Int): (@Composable () -> Unit)? =
    if (show) {
        { Text(stringResource(message)) }
    } else {
        null
    }

@Preview(showBackground = true)
@Composable
private fun FirstRunSetupStepPreview() {
    SecuroTheme {
        FirstRunSetupStep(
            state = OnboardingUiState.FirstRunSetup(
                url = (ServerUrl.parse("securo.lan") as ServerUrlParseResult.Valid).url,
                form = AdminForm(name = "Alex", email = "alex@example", currency = "USD"),
                errors = setOf(AdminFormError.INVALID_EMAIL),
            ),
            onAction = {},
        )
    }
}
