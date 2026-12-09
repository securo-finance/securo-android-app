package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import kotlinx.datetime.LocalDate

@Composable
internal fun ScheduleDetailRoute(
    scheduleId: String,
    onEdit: () -> Unit,
    onEditTerm: (String?) -> Unit,
    onOpenInvoice: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScheduleDetailViewModel = hiltViewModel<ScheduleDetailViewModel, ScheduleDetailViewModel.Factory>(
        key = scheduleId,
        creationCallback = { factory -> factory.create(scheduleId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val link by viewModel.linking.state.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(uiState.isGone) { if (uiState.isGone) currentOnBack() }
    ScheduleDetailScreen(
        uiState = uiState,
        link = link,
        callbacks = ScheduleCallbacks(
            onRefresh = { viewModel.refresh(showProgress = true) },
            onRetry = { viewModel.refresh(force = true) },
            onEdit = onEdit,
            onEditTerm = onEditTerm,
            onOpenInvoice = onOpenInvoice,
            onPause = viewModel::pause,
            onResume = viewModel::resume,
            onEnd = viewModel::end,
            onGenerate = viewModel::generate,
            onDelete = viewModel::delete,
            onOpenLink = { uiState.schedule?.let(viewModel.linking::open) },
            onLinkInvoice = viewModel.linking::selectInvoice,
            onLinkPeriod = viewModel.linking::selectPeriod,
            onLink = viewModel.linking::link,
            onCloseLink = viewModel.linking::close,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

/** What the agreement's detail can ask for. */
internal class ScheduleCallbacks(
    val onRefresh: () -> Unit,
    val onRetry: () -> Unit,
    val onEdit: () -> Unit,
    /** Opens a term (`null`: a new one, a raise). */
    val onEditTerm: (String?) -> Unit,
    val onOpenInvoice: (String) -> Unit,
    val onPause: () -> Unit,
    val onResume: () -> Unit,
    val onEnd: (ScheduleEndReason, LocalDate?) -> Unit,
    val onGenerate: () -> Unit,
    val onDelete: () -> Unit,
    val onOpenLink: () -> Unit,
    val onLinkInvoice: (String) -> Unit,
    val onLinkPeriod: (LocalDate) -> Unit,
    val onLink: () -> Unit,
    val onCloseLink: () -> Unit,
    val onDismissMessage: () -> Unit,
)

/**
 * One recurring agreement: what it is and its figures, its prices over time, its invoices, and
 * what may be done next; viewers only look.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleDetailScreen(
    uiState: ScheduleDetailUiState,
    link: LinkUiState,
    callbacks: ScheduleCallbacks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { scheduleMessageText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            callbacks.onDismissMessage()
        }
    }
    val schedule = uiState.schedule
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = schedule?.name ?: stringResource(R.string.feature_invoices_ui_schedule),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = callbacks.onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            when {
                schedule == null && uiState.error != null -> Box(
                    Modifier.fillMaxSize().padding(dims.spacing.l),
                    contentAlignment = Alignment.TopCenter
                ) {
                    ErrorState(
                        message = invoicesErrorText(uiState.error),
                        onRetry = callbacks.onRetry
                    )
                }

                schedule == null -> ShimmerCards(Modifier.fillMaxSize().padding(dims.spacing.l))
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .wrapContentWidth()
                        .contentWidth()
                        .padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    val actions = actionsFor(schedule, LocalWorkspaceAccess.current.canWrite)
                    ScheduleHeaderCard(schedule)
                    TermsCard(schedule, actions.canChangeTerms, callbacks.onEditTerm)
                    ScheduleInvoicesCard(
                        uiState.invoices,
                        uiState.numberPrefix,
                        actions.canLink && !uiState.isWorking,
                        callbacks.onOpenInvoice,
                        callbacks.onOpenLink
                    )
                    ScheduleActionButtons(actions, uiState.isWorking, callbacks)
                }
            }
        }
    }
    if (link.isOpen) LinkInvoiceSheet(link, callbacks)
}

/** Generate now, Edit, Pause or Resume, then End and Delete (both confirmed). */
@Composable
private fun ScheduleActionButtons(
    actions: ScheduleActions,
    working: Boolean,
    callbacks: ScheduleCallbacks,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var confirmGenerate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var ending by rememberSaveable { mutableStateOf(false) }
    val enabled = !working
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        if (actions.canGenerate) {
            Button(
                onClick = { confirmGenerate = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_invoices_ui_schedule_generate)) }
        }
        if (actions.canEdit) {
            OutlinedButton(
                onClick = callbacks.onEdit,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_invoices_ui_edit)) }
        }
        if (actions.canPause) {
            OutlinedButton(
                onClick = callbacks.onPause,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_invoices_ui_schedule_pause)) }
        }
        if (actions.canResume) {
            Button(
                onClick = callbacks.onResume,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_invoices_ui_schedule_resume)) }
        }
        val danger =
            ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        if (actions.canEnd) {
            OutlinedButton(
                onClick = { ending = true },
                enabled = enabled,
                colors = danger,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_schedule_end))
            }
        }
        if (actions.canDelete) {
            OutlinedButton(
                onClick = { confirmDelete = true },
                enabled = enabled,
                colors = danger,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_delete))
            }
        }
    }
    if (confirmGenerate) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_schedule_generate_title),
            text = stringResource(R.string.feature_invoices_ui_schedule_generate_body),
            confirmText = stringResource(R.string.feature_invoices_ui_schedule_generate),
            onConfirm = {
                confirmGenerate = false
                callbacks.onGenerate()
            },
            onDismiss = { confirmGenerate = false },
        )
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_schedule_delete_title),
            text = stringResource(R.string.feature_invoices_ui_schedule_delete_body),
            confirmText = stringResource(R.string.feature_invoices_ui_delete),
            onConfirm = {
                confirmDelete = false
                callbacks.onDelete()
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
        )
    }
    if (ending) {
        EndScheduleDialog(
            onEnd = { reason, date ->
                ending = false
                callbacks.onEnd(reason, date)
            },
            onDismiss = { ending = false },
        )
    }
}

@Composable
@ReadOnlyComposable
private fun scheduleMessageText(message: ScheduleMessage): String = when (message) {
    ScheduleMessage.Paused -> stringResource(R.string.feature_invoices_ui_schedule_paused_done)
    ScheduleMessage.Resumed -> stringResource(R.string.feature_invoices_ui_schedule_resumed_done)
    ScheduleMessage.Ended -> stringResource(R.string.feature_invoices_ui_schedule_ended_done)
    ScheduleMessage.Linked -> stringResource(R.string.feature_invoices_ui_schedule_linked_done)
    is ScheduleMessage.Generated -> if (message.count == 0) {
        stringResource(R.string.feature_invoices_ui_schedule_generated_none)
    } else {
        pluralStringResource(
            R.plurals.feature_invoices_ui_schedule_generated,
            message.count,
            message.count
        )
    }

    is ScheduleMessage.Failed -> invoicesErrorText(message.error, message.code, message.detail)
}
