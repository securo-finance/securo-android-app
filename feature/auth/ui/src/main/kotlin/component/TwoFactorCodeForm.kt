package com.usesecuro.feature.auth.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.auth.ui.R
import com.usesecuro.feature.auth.ui.signin.ButtonProgress
import com.usesecuro.feature.auth.ui.signin.SignInError
import com.usesecuro.feature.auth.ui.signin.messageRes

/** Securo's authenticator codes are 6 digits. */
internal const val TOTP_LENGTH = 6

/** What was typed or pasted ("123 456") as a code: its digits, at most [TOTP_LENGTH]. */
internal fun String.toTotpCode(): String = filter(Char::isDigit).take(TOTP_LENGTH)

/** The authenticator code and its button: signing in, and signing back in after the fingerprint. */
@Composable
internal fun TwoFactorCodeForm(
    code: String,
    error: SignInError?,
    isSubmitting: Boolean,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val autoFocus = rememberAutoFocus()
    // Checking the code disabled the field and closed the keyboard: a refused one is typed again right away.
    LaunchedEffect(error) { if (error != null) autoFocus.requestFocus() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l)) {
        SecuroTextField(
            value = code,
            onValueChange = onCodeChange,
            label = { Text(stringResource(R.string.feature_auth_ui_2fa_code)) },
            singleLine = true,
            enabled = !isSubmitting,
            isError = error != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            textStyle = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.focusRequester(autoFocus)
                .fillMaxWidth()
                .semantics { contentType = ContentType.SmsOtpCode },
        )
        error?.let { ErrorText(stringResource(it.messageRes())) }
        Button(
            onClick = onSubmit,
            enabled = !isSubmitting && code.length == TOTP_LENGTH,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isSubmitting) ButtonProgress() else Text(stringResource(R.string.feature_auth_ui_2fa_verify))
        }
    }
}

@PreviewLightDark
@Composable
private fun TwoFactorCodeFormPreview() {
    SecuroTheme {
        TwoFactorCodeForm(
            code = "123",
            error = SignInError.INVALID_CODE,
            isSubmitting = false,
            onCodeChange = {},
            onSubmit = {},
        )
    }
}
