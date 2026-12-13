package com.usesecuro.feature.settings.ui.twofactor

import com.usesecuro.core.ui.state.centeredState
import com.usesecuro.core.designsystem.theme.centeredScroll
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.LoadingDialog
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.ui.R
import com.usesecuro.feature.settings.ui.messageRes

@Composable
internal fun TwoFactorRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TwoFactorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TwoFactorScreen(
        uiState = uiState,
        actions = TwoFactorActions(
            onStartSetup = viewModel::startSetup,
            onEnable = viewModel::enable,
            onDisable = viewModel::disable,
            onRetry = viewModel::load,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

internal data class TwoFactorActions(
    val onStartSetup: () -> Unit = {},
    val onEnable: (String) -> Unit = {},
    val onDisable: (CharArray, String) -> Unit = { _, _ -> },
    val onRetry: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

@Composable
internal fun TwoFactorScreen(
    uiState: TwoFactorUiState,
    actions: TwoFactorActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    val message = uiState.message?.let { messageText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            actions.onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_settings_ui_two_factor),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.isLoading -> ShimmerLines(Modifier.padding(dims.spacing.l))
                uiState.loadError != null -> ErrorState(
                    message = stringResource(uiState.loadError.messageRes),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )

                else -> Column(
                    modifier = Modifier.fillMaxSize()
                        .centeredScroll(rememberScrollState())
                        .padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
                ) {
                    val setup = uiState.setup
                    when {
                        uiState.enabled -> TurnOffSection(
                            isWorking = uiState.isWorking,
                            onDisable = actions.onDisable
                        )

                        setup != null -> SetupSection(
                            setup,
                            isWorking = uiState.isWorking,
                            onEnable = actions.onEnable
                        )

                        else -> IntroSection(
                            fingerprintEnabled = uiState.fingerprintEnabled,
                            isWorking = uiState.isWorking,
                            onStart = actions.onStartSetup
                        )
                    }
                }
            }
        }
    }
    if (uiState.isWorking) LoadingDialog()
}

/** Off: what it does, and the button that asks Securo for a secret. */
@Composable
private fun ColumnScope.IntroSection(
    fingerprintEnabled: Boolean,
    isWorking: Boolean,
    onStart: () -> Unit
) {
    StatusLine(enabled = false)
    Text(
        stringResource(R.string.feature_settings_ui_two_factor_intro),
        style = MaterialTheme.typography.bodyLarge
    )
    if (fingerprintEnabled) {
        Text(
            stringResource(R.string.feature_settings_ui_two_factor_fingerprint_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Button(onClick = onStart, enabled = !isWorking, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.feature_settings_ui_two_factor_set_up))
    }
}

@Composable
@ReadOnlyComposable
private fun messageText(message: TwoFactorMessage): String = when (message) {
    is TwoFactorMessage.Failed -> message.detail?.takeIf { message.error == SettingsError.REJECTED }
        ?: stringResource(message.error.messageRes)

    is TwoFactorMessage.TurnedOn -> stringResource(
        if (message.fingerprintTurnedOff) R.string.feature_settings_ui_two_factor_turned_on_fingerprint else R.string.feature_settings_ui_two_factor_turned_on,
    )

    TwoFactorMessage.TurnedOff -> stringResource(R.string.feature_settings_ui_two_factor_turned_off)
}
