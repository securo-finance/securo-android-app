package com.usesecuro.feature.auth.ui.signin

import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.auth.ui.R
import com.usesecuro.feature.auth.ui.component.AuthHeader
import com.usesecuro.feature.auth.ui.component.AuthLayout
import com.usesecuro.feature.auth.ui.component.ErrorText

/** Create an account: same fields and rules as the Securo web register page. */
@Composable
internal fun ColumnScope.RegisterStep(
    step: SignInStep.Register,
    serverHost: String?,
    onAction: (SignInAction) -> Unit,
) {
    val form = step.form
    val enabled = !step.isSubmitting
    val onFormChange: (RegistrationForm) -> Unit =
        { onAction(SignInAction.RegistrationChanged(it)) }

    AuthHeader(
        title = stringResource(R.string.feature_auth_ui_register_title),
        body = serverHost?.let { stringResource(R.string.feature_auth_ui_register_body, it) }
            ?: stringResource(R.string.feature_auth_ui_register_body_no_host),
    )
    val autoFocus = rememberAutoFocus()
    SecuroTextField(
        value = form.email,
        onValueChange = { onFormChange(form.copy(email = it)) },
        label = { Text(stringResource(R.string.feature_auth_ui_email)) },
        isError = RegistrationFormError.INVALID_EMAIL in step.formErrors,
        supportingText = fieldError(
            RegistrationFormError.INVALID_EMAIL in step.formErrors,
            R.string.feature_auth_ui_register_error_email,
        ),
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.focusRequester(autoFocus)
            .fillMaxWidth()
            .semantics { contentType = ContentType.EmailAddress + ContentType.NewUsername },
    )
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = form.password,
        onValueChange = { onFormChange(form.copy(password = it)) },
        label = { Text(stringResource(R.string.feature_auth_ui_password)) },
        isError = RegistrationFormError.PASSWORD_TOO_SHORT in step.formErrors,
        supportingText = { Text(stringResource(R.string.feature_auth_ui_register_password_hint)) },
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
        label = { Text(stringResource(R.string.feature_auth_ui_register_confirm_password)) },
        isError = RegistrationFormError.PASSWORDS_DIFFER in step.formErrors,
        supportingText = fieldError(
            RegistrationFormError.PASSWORDS_DIFFER in step.formErrors,
            R.string.feature_auth_ui_register_error_password_mismatch,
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
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = {
            if (step.canSubmit) onAction(SignInAction.SubmitRegistration) else defaultKeyboardAction(
                ImeAction.Done
            )
        }),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentType = ContentType.NewPassword },
    )
    CurrencyPicker(
        selectedCode = form.currency,
        currencies = step.currencies,
        onSelect = { onFormChange(form.copy(currency = it.code)) },
        label = stringResource(R.string.feature_auth_ui_register_currency),
        enabled = enabled,
        isError = RegistrationFormError.INVALID_CURRENCY in step.formErrors,
        supportingText = {
            Text(
                stringResource(
                    if (RegistrationFormError.INVALID_CURRENCY in step.formErrors) {
                        R.string.feature_auth_ui_register_error_currency
                    } else {
                        R.string.feature_auth_ui_register_currency_hint
                    },
                ),
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
    step.error?.let { error ->
        ErrorText(step.serverMessage?.takeIf { it.isNotBlank() }
            ?: stringResource(error.messageRes()))
    }
    Button(
        onClick = { onAction(SignInAction.SubmitRegistration) },
        enabled = step.canSubmit,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (step.isSubmitting) ButtonProgress() else Text(stringResource(R.string.feature_auth_ui_register_submit))
    }
    TextButton(
        onClick = { onAction(SignInAction.BackToCredentials) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_auth_ui_register_have_account))
    }
}

private fun fieldError(show: Boolean, message: Int): (@Composable () -> Unit)? =
    if (show) {
        { Text(stringResource(message)) }
    } else {
        null
    }

@Preview(showBackground = true)
@Composable
private fun RegisterStepPreview() {
    SecuroTheme {
        AuthLayout {
            RegisterStep(
                step = SignInStep.Register(
                    form = RegistrationForm(email = "alex@example", currency = "USD"),
                    formErrors = setOf(RegistrationFormError.INVALID_EMAIL),
                ),
                serverHost = "securo.lan",
                onAction = {},
            )
        }
    }
}
