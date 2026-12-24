package com.usesecuro.feature.onboarding.ui.component

import com.usesecuro.core.designsystem.R as DesignR
import com.usesecuro.core.ui.R as CoreUiR
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.permission.LocalNetworkPermissionDialogs
import com.usesecuro.core.ui.permission.rememberLocalNetworkPermission
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError
import com.usesecuro.feature.onboarding.ui.ClientCertificateUiState
import com.usesecuro.feature.onboarding.ui.OnboardingAction
import com.usesecuro.feature.onboarding.ui.OnboardingUiState
import com.usesecuro.feature.onboarding.ui.R

@Composable
internal fun EnterServerStep(
    state: OnboardingUiState,
    clientCertificate: ClientCertificateUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var showCertImportOptions by remember { mutableStateOf(false) }

    if (state !is OnboardingUiState.EnterServer) return
    LocalNetworkRequest(requests = state.localNetworkRequests, onAllowed = { onAction(OnboardingAction.Connect) })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // The brand at the top of the first screen (the title names Securo, so it's decorative).
        Image(
            painter = painterResource(DesignR.drawable.core_designsystem_securo_logo),
            contentDescription = null,
            modifier = Modifier.width(dims.component.logo),
        )
        StepHeader(
            title = stringResource(R.string.feature_onboarding_ui_server_title),
            body = stringResource(R.string.feature_onboarding_ui_server_body),
        )
        val autoFocus = rememberAutoFocus()
        SecuroTextField(
            value = state.input,
            onValueChange = { onAction(OnboardingAction.ServerInputChanged(it)) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_server_label)) },
            placeholder = { Text(stringResource(R.string.feature_onboarding_ui_server_placeholder)) },
            isError = state.error != null || state.needsLocalNetwork,
            enabled = !state.isConnecting,
            supportingText = {
                Text(
                    when {
                        state.error != null -> stringResource(state.error.messageRes())
                        state.needsLocalNetwork -> stringResource(CoreUiR.string.core_ui_local_network_needed)
                        else -> stringResource(R.string.feature_onboarding_ui_server_hint)
                    },
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onAction(OnboardingAction.Connect) }),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
        )
        Button(
            onClick = { onAction(OnboardingAction.Connect) },
            enabled = state.input.isNotBlank() && !state.isConnecting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_onboarding_ui_connect))
        }

        AnimatedVisibility(!showCertImportOptions) {
            TextButton(onClick = { showCertImportOptions = true }) {
                Text(stringResource(R.string.feature_onboarding_ui_import_cert_text_btn))
            }
        }

        AnimatedVisibility(showCertImportOptions) {
            ClientCertificateSection(state = clientCertificate, onAction = onAction)
        }
    }
}

/** Explains and asks for the local network once Connect needs it, and goes on when it's allowed. */
@Composable
private fun LocalNetworkRequest(requests: Int, onAllowed: () -> Unit) {
    val permission = rememberLocalNetworkPermission()
    val currentOnAllowed by rememberUpdatedState(onAllowed)
    // Allowed in the system prompt, or in Settings and back.
    LaunchedEffect(requests, permission.isGranted) {
        when {
            requests == 0 -> Unit
            permission.isGranted -> currentOnAllowed()
            else -> permission.explainAndRequest()
        }
    }
    LocalNetworkPermissionDialogs(permission)
}

private fun ServerUrlError.messageRes(): Int = when (this) {
    ServerUrlError.EMPTY -> R.string.feature_onboarding_ui_error_url_empty
    ServerUrlError.MALFORMED -> R.string.feature_onboarding_ui_error_url_malformed
    ServerUrlError.INSECURE_SCHEME -> R.string.feature_onboarding_ui_error_url_insecure
    ServerUrlError.UNSUPPORTED_SCHEME -> R.string.feature_onboarding_ui_error_url_scheme
    ServerUrlError.CONTAINS_CREDENTIALS -> R.string.feature_onboarding_ui_error_url_credentials
    ServerUrlError.CONTAINS_QUERY -> R.string.feature_onboarding_ui_error_url_query
}

@Preview(showBackground = true)
@Composable
private fun EnterServerStepPreview() {
    SecuroTheme {
        EnterServerStep(
            state = OnboardingUiState.EnterServer(
                // The insecure address this preview shows the error for.
                input = "http://securo.lan", // NOSONAR
                error = ServerUrlError.INSECURE_SCHEME
            ),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}
