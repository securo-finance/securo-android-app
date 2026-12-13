package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.form.SecuroTextField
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText

@Composable
internal fun ScheduleEditorRoute(
    scheduleId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScheduleEditorViewModel = hiltViewModel<ScheduleEditorViewModel, ScheduleEditorViewModel.Factory>(
        key = scheduleId.orEmpty(),
        creationCallback = { factory -> factory.create(scheduleId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) currentOnDone() }
    ScheduleEditorScreen(
        uiState = uiState,
        onFormChange = { edited = true; viewModel.updateForm(it) },
        onSave = viewModel::save,
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier
    )
}

private const val NO_CLIENT = "none"

/**
 * The agreement form: name, client, currency, how often and how long, the payment terms and
 * notes; a new agreement also takes its first price. Save is the last control.
 */
@Composable
internal fun ScheduleEditorScreen(
    uiState: ScheduleEditorUiState,
    onFormChange: (ScheduleForm) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val title =
        if (uiState.isNew) R.string.feature_invoices_ui_schedule_new else R.string.feature_invoices_ui_schedule_edit
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(title), onBack = onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.loadError != null -> ErrorState(
                    message = invoicesErrorText(uiState.loadError),
                    onRetry = onBack,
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
                    val form = uiState.form
                    SecuroTextField(
                        value = form.name,
                        onValueChange = { onFormChange(form.copy(name = it.take(MAX_SCHEDULE_NAME))) },
                        label = { Text(stringResource(R.string.feature_invoices_ui_schedule_name)) },
                        singleLine = true,
                        isError = uiState.showErrors && form.name.isBlank(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
                    )
                    ClientField(uiState, onFormChange)
                    CurrencyPicker(
                        selectedCode = form.currency,
                        currencies = uiState.currencies,
                        onSelect = { onFormChange(form.copy(currency = it.code)) },
                        enabled = !uiState.isLocked,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (uiState.isLocked) Hint(stringResource(R.string.feature_invoices_ui_schedule_locked_hint))
                    AgreementFields(
                        form = form.agreement,
                        onChange = { onFormChange(form.copy(agreement = it)) },
                        startHint = stringResource(R.string.feature_invoices_ui_schedule_start_hint),
                        termsHint = pluralStringResource(
                            R.plurals.feature_invoices_ui_schedule_terms_default,
                            uiState.settings.paymentTermsDays,
                            uiState.settings.paymentTermsDays
                        ),
                        cadenceLocked = uiState.isLocked,
                    )
                    if (uiState.isNew) {
                        Text(
                            stringResource(R.string.feature_invoices_ui_schedule_price),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TermFields(
                            term = form.term,
                            onChange = { onFormChange(form.copy(term = it)) },
                            currency = form.currency,
                            showTax = uiState.settings.taxFields != TaxFields.HIDDEN,
                            catalog = uiState.catalog,
                            showDate = false,
                            focusFirstLine = false,
                        )
                    }
                    SecuroTextField(
                        value = form.notes,
                        onValueChange = { onFormChange(form.copy(notes = it)) },
                        label = { Text(stringResource(R.string.feature_invoices_ui_notes)) },
                        supportingText = { Text(stringResource(R.string.feature_invoices_ui_schedule_notes_hint)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(dims.spacing.s))
                    val problem = form.firstError(uiState.settings.taxFields, uiState.isNew)
                        .takeIf { uiState.showErrors }?.let { scheduleFormErrorText(it) }
                        ?: uiState.failure?.let { invoicesErrorText(it.error, it.code, it.detail) }
                    problem?.let { ProblemCard(it) }
                    when {
                        !LocalWorkspaceAccess.current.canWrite -> ReadOnlyNotice()
                        uiState.isEnded -> Hint(stringResource(R.string.feature_invoices_ui_code_schedule_ended))
                        else -> Button(
                            onClick = onSave,
                            enabled = !uiState.isSaving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(if (uiState.isNew) R.string.feature_invoices_ui_schedule_create else R.string.feature_invoices_ui_save_changes))
                        }
                    }
                }
            }
        }
    }
}

/** Who the agreement bills: no client, or one of the payees (searchable). */
@Composable
private fun ClientField(
    uiState: ScheduleEditorUiState,
    onFormChange: (ScheduleForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val form = uiState.form
    val missing = form.payeeId?.takeIf { id -> uiState.payees.none { it.id == id } }
        ?.let { SheetOption(it, uiState.schedule?.payeeName ?: it) }
    SheetSelectField(
        label = stringResource(R.string.feature_invoices_ui_client),
        options = listOf(
            SheetOption(
                NO_CLIENT,
                stringResource(R.string.feature_invoices_ui_no_client)
            )
        ) +
                listOfNotNull(missing) +
                uiState.payees.map { SheetOption(it.id, it.name) },
        selectedId = form.payeeId ?: NO_CLIENT,
        onSelect = { id -> onFormChange(form.copy(payeeId = id.takeIf { it != NO_CLIENT })) },
        searchHint = stringResource(R.string.feature_invoices_ui_client_search),
        modifier = modifier.fillMaxWidth(),
    )
}

/** A quiet line of explanation. */
@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}
