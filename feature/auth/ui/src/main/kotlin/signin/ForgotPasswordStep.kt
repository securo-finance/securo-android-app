package com.usesecuro.feature.auth.ui.signin

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.auth.ui.R
import com.usesecuro.feature.auth.ui.component.AuthHeader
import com.usesecuro.feature.auth.ui.component.ErrorText

/**
 * "Forgot password?", like the Securo web page: the server emails a link to its own web page, where
 * the new password is chosen. Once sent, the step says so without telling whether the address has
 * an account, as the server doesn't either.
 */
@Composable
internal fun ColumnScope.ForgotPasswordStep(
    step: SignInStep.ForgotPassword,
    serverHost: String?,
    onAction: (SignInAction) -> Unit,
) {
    val sentTo = step.sentTo
    if (sentTo != null) {
        AuthHeader(
            title = stringResource(R.string.feature_auth_ui_forgot_sent_title),
            body = stringResource(R.string.feature_auth_ui_forgot_sent_body, sentTo),
        )
        Button(
            onClick = { onAction(SignInAction.BackToCredentials) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_auth_ui_forgot_back))
        }
    } else {
        ForgotPasswordForm(step, serverHost, onAction)
    }
}

@Composable
private fun ColumnScope.ForgotPasswordForm(
    step: SignInStep.ForgotPassword,
    serverHost: String?,
    onAction: (SignInAction) -> Unit,
) {
    val enabled = !step.isSubmitting
    AuthHeader(
        title = stringResource(R.string.feature_auth_ui_forgot_title),
        body = serverHost?.let { stringResource(R.string.feature_auth_ui_forgot_body, it) }
            ?: stringResource(R.string.feature_auth_ui_forgot_body_no_host),
    )
    val autoFocus = rememberAutoFocus(enabled = step.email.isBlank())
    SecuroTextField(
        value = step.email,
        onValueChange = { onAction(SignInAction.ForgotPasswordEmailChanged(it)) },
        label = { Text(stringResource(R.string.feature_auth_ui_email)) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onAction(SignInAction.SubmitForgotPassword) }),
        modifier = Modifier.focusRequester(autoFocus)
            .fillMaxWidth()
            .semantics { contentType = ContentType.Username + ContentType.EmailAddress },
    )
    step.error?.let { ErrorText(stringResource(it.messageRes())) }
    Button(
        onClick = { onAction(SignInAction.SubmitForgotPassword) },
        enabled = step.canSubmit,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (step.isSubmitting) ButtonProgress() else Text(stringResource(R.string.feature_auth_ui_forgot_submit))
    }
    TextButton(
        onClick = { onAction(SignInAction.BackToCredentials) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_auth_ui_forgot_back))
    }
}
