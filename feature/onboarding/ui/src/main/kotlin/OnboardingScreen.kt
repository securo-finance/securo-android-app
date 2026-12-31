package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import com.usesecuro.feature.onboarding.ui.component.AccountReadyStep
import com.usesecuro.feature.onboarding.ui.component.EmailStep
import com.usesecuro.feature.onboarding.ui.component.PlansFooter
import com.usesecuro.feature.onboarding.ui.component.PlansStep
import com.usesecuro.feature.onboarding.ui.component.StepBackButton
import com.usesecuro.feature.onboarding.ui.component.WelcomeStep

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
    val hasBackButton = uiState is OnboardingUiState.Plans || uiState is OnboardingUiState.Email
    val scrollState = rememberScrollState()
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasBackButton) {
                StepBackButton(
                    onBack = { onAction(OnboardingAction.Back) },
                    enabled = (uiState as? OnboardingUiState.Email)?.isPaying != true,
                    modifier = Modifier.padding(horizontal = dims.spacing.s, vertical = dims.spacing.s),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(
                        start = dims.spacing.xl,
                        end = dims.spacing.xl,
                        // Under the back arrow and above the pinned button, the step needs less air.
                        top = if (hasBackButton) dims.spacing.s else dims.spacing.xxl,
                        bottom = if (uiState is OnboardingUiState.Plans) dims.spacing.s else dims.spacing.xxl,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                // At most the content width, centered, on tablets.
                when (uiState) {
                    is OnboardingUiState.Welcome -> WelcomeStep(uiState, onAction, modifier = Modifier.contentWidth())
                    is OnboardingUiState.Plans -> PlansStep(uiState, onAction, modifier = Modifier.contentWidth())
                    is OnboardingUiState.Email -> EmailStep(uiState, onAction, modifier = Modifier.contentWidth())
                    is OnboardingUiState.AccountReady ->
                        AccountReadyStep(uiState, onAction, modifier = Modifier.contentWidth())
                    else -> EnterServerStep(uiState, clientCertificate, onAction, modifier = Modifier.contentWidth())
                }

                // Back from the address step returns to the welcome screen, on builds that have one.
                BackHandler(enabled = (uiState as? OnboardingUiState.EnterServer)?.canGoBack == true) {
                    onAction(OnboardingAction.BackToWelcome)
                }
                // Back from the plans and the e-mail steps goes one step back, like their arrow.
                BackHandler(enabled = uiState is OnboardingUiState.Plans || uiState is OnboardingUiState.Email) {
                    onAction(OnboardingAction.Back)
                }

                ContentLoadingProgressIndicator(
                    showLoadingDialog = true,
                    isLoading = when (uiState) {
                        is OnboardingUiState.EnterServer -> uiState.isConnecting
                        is OnboardingUiState.Welcome -> uiState.isConnecting
                        is OnboardingUiState.Email -> uiState.isPaying
                        is OnboardingUiState.AccountReady -> uiState.isConnecting
                        else -> false
                    },
                )

                when (uiState) {
                    is OnboardingUiState.Welcome -> uiState.failure?.let { FailureDialog(it, onAction) }
                    is OnboardingUiState.AccountReady -> uiState.failure?.let { FailureDialog(it, onAction) }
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
            if (uiState is OnboardingUiState.Plans) {
                // A hairline where the plans run on under the pinned button, so the cut reads as
                // "more above the button", not as the end of the list.
                if (scrollState.canScrollForward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                PlansFooter(
                    state = uiState,
                    onAction = onAction,
                    modifier = Modifier
                        .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.l)
                        .contentWidth(),
                )
            }
        }
    }
}
