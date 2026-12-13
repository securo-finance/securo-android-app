package com.usesecuro.feature.invoices.ui.settings

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.designsystem.theme.contentWidth
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.settle.ProblemCard

@Composable
internal fun InvoiceSettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InvoiceSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val logo by viewModel.logo.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.logo.upload(uri?.toString())
    }
    InvoiceSettingsScreen(
        uiState = uiState,
        logo = logo,
        actions = SettingsActions(
            onFormChange = { edited = true; viewModel.updateForm(it) },
            onPreset = viewModel::selectPreset,
            onSave = {
                edited = false
                viewModel.save()
            },
            onRetry = viewModel::load,
            onPickLogo = {
                try {
                    picker.launch(LogoMimeTypes)
                } catch (_: ActivityNotFoundException) {
                    // No document picker on this device: nothing to pick from.
                }
            },
            onRemoveLogo = viewModel.logo::remove,
            onDismissMessage = {
                viewModel.dismissSaved()
                viewModel.logo.dismissMessage()
            },
        ),
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

/** What the settings screen can ask for. */
internal class SettingsActions(
    val onFormChange: (InvoiceSettingsForm) -> Unit,
    val onPreset: (InvoicePreset) -> Unit,
    val onSave: () -> Unit,
    val onRetry: () -> Unit,
    val onPickLogo: () -> Unit,
    val onRemoveLogo: () -> Unit,
    val onDismissMessage: () -> Unit,
)

/**
 * Invoicing settings: how invoices behave (preset, line items, drafts, tax fields, payment terms),
 * how they're numbered, what documents show (issuer name, payment details, footer, accent, logo)
 * and who issues them (legal name, address, tax registrations). Viewers see it read only.
 */
@Composable
internal fun InvoiceSettingsScreen(
    uiState: InvoiceSettingsUiState,
    logo: LogoState,
    actions: SettingsActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = logo.message?.let { logoMessageText(it) }
        ?: stringResource(R.string.feature_invoices_ui_settings_saved).takeIf { uiState.saved }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            actions.onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_invoices_ui_settings_title),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.loadError != null -> ErrorState(
                    message = invoicesErrorText(uiState.loadError),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.l).centeredState()
                )

                uiState.isLoading -> ShimmerForm()
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .wrapContentWidth()
                        .contentWidth()
                        .padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    val canWrite = LocalWorkspaceAccess.current.canWrite
                    BehaviourSection(uiState.form, canWrite, actions)
                    NumberingSection(
                        uiState.form,
                        uiState.settings.nextNumber,
                        canWrite,
                        actions.onFormChange
                    )
                    DocumentSection(uiState.form, canWrite, actions.onFormChange)
                    LogoSection(
                        logo,
                        hasLogo = uiState.settings.logoId != null,
                        canWrite = canWrite,
                        onPick = actions.onPickLogo,
                        onRemove = actions.onRemoveLogo
                    )
                    IssuerSection(
                        uiState.form,
                        uiState.issuer.taxJurisdiction,
                        uiState.taxIdKinds,
                        canWrite,
                        actions.onFormChange
                    )
                    Spacer(Modifier.height(dims.spacing.s))
                    if (canWrite) {
                        val problem = uiState.form.firstError()?.takeIf { uiState.showErrors }
                            ?.let { stringResource(it.messageRes) }
                            ?: uiState.failure?.let {
                                invoicesErrorText(
                                    it.error,
                                    it.code,
                                    it.detail
                                )
                            }
                        problem?.let { ProblemCard(it) }
                        Button(
                            onClick = actions.onSave,
                            enabled = !uiState.isSaving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.feature_invoices_ui_save_changes))
                        }
                    } else {
                        ReadOnlyNotice()
                    }
                }
            }
        }
    }
}
