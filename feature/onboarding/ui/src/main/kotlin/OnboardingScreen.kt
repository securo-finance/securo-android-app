package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ContentLoadingProgressIndicator
import com.usesecuro.feature.onboarding.ui.component.EnterServerStep
import com.usesecuro.feature.onboarding.ui.component.FailureDialog
import com.usesecuro.feature.onboarding.ui.component.FirstRunSetupStep

@Composable
internal fun OnboardingRoute(
    onOnboardingComplete: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clientCertificate by viewModel.clientCertificate.collectAsStateWithLifecycle()
    val currentOnComplete by rememberUpdatedState(onOnboardingComplete)

    LaunchedEffect(uiState) {
        if (uiState is OnboardingUiState.Completed) currentOnComplete()
    }

    // Android 17 blocks a local address before the server check. Changing server opens this
    // screen again, so the next address is asked about here too.
    val localNetwork = rememberLocalNetworkConnectController(
        onProceed = { viewModel.onAction(OnboardingAction.Connect) },
        onDenied = { viewModel.onAction(OnboardingAction.LocalNetworkPermissionDenied) },
    )
    OnboardingScreen(
        uiState = uiState,
        clientCertificate = clientCertificate,
        onAction = { action ->
            val input = (uiState as? OnboardingUiState.EnterServer)?.input
            if (action == OnboardingAction.Connect && input != null) {
                localNetwork.onConnect(input)
            } else {
                viewModel.onAction(action)
            }
        },
        modifier = modifier,
    )
    LocalNetworkPermissionDialog(
        visible = localNetwork.explain,
        onConfirm = localNetwork.onConfirm,
        onDismiss = localNetwork.onDismiss,
    )
}

@Composable
internal fun OnboardingScreen(
    uiState: OnboardingUiState,
    clientCertificate: ClientCertificateUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.xxl)
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            // At most the content width, centered, on tablets.
            EnterServerStep(
                uiState,
                clientCertificate,
                onAction,
                modifier = Modifier.contentWidth()
            )

            ContentLoadingProgressIndicator(
                showLoadingDialog = true,
                isLoading = (uiState as? OnboardingUiState.EnterServer)?.isConnecting == true,
            )

            when (uiState) {
                is OnboardingUiState.EnterServer -> uiState.failure?.let {
                    FailureDialog(
                        it,
                        onAction
                    )
                }

                is OnboardingUiState.FirstRunSetup -> FirstRunSetupStep(uiState, onAction)
                else -> Unit
            }
        }
    }
}
