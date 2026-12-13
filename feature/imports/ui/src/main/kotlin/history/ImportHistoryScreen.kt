package com.usesecuro.feature.imports.ui.history

import com.usesecuro.core.designsystem.icon.SecuroIcons
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.imports.repositoryapi.ImportLog
import com.usesecuro.feature.imports.ui.R
import com.usesecuro.feature.imports.ui.importsErrorText
import com.usesecuro.feature.imports.ui.moneyOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun ImportHistoryRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImportHistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ImportHistoryScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh() },
        onUndo = viewModel::undo,
        onDismissMessage = viewModel::dismissMessage,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportHistoryScreen(
    uiState: ImportHistoryUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onUndo: (ImportLog) -> Unit,
    onDismissMessage: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = when (val current = uiState.message) {
        is HistoryMessage.Undone -> stringResource(
            R.string.feature_imports_ui_undone,
            current.fileName
        )

        is HistoryMessage.Failed -> importsErrorText(current.error, current.detail)
        null -> null
    }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onDismissMessage()
        }
    }
    var confirmUndo by rememberSaveable { mutableStateOf<String?>(null) }
    val canWrite = LocalWorkspaceAccess.current.canWrite

    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_imports_ui_history),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val side = dims.spacing.l + dims.contentSidePadding(maxWidth)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = side,
                        end = side,
                        top = dims.spacing.l,
                        bottom = dims.spacing.xl
                    ),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    val logs = uiState.logs
                    when {
                        logs == null && uiState.error != null -> emptyStateItem(key = ImportHistoryScreenItem.ERROR.key) {
                            ErrorState(
                                message = importsErrorText(uiState.error, null),
                                onRetry = onRetry,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        logs == null -> item(key = ImportHistoryScreenItem.LOADING.key) { ShimmerList() }
                        logs.isEmpty() -> emptyStateItem(key = ImportHistoryScreenItem.EMPTY.key) {
                            EmptyState(
                                message = stringResource(R.string.feature_imports_ui_history_empty),
                                title = stringResource(R.string.feature_imports_ui_history_empty_title),
                                icon = painterResource(SecuroIcons.Import),
                                modifier = Modifier.fillMaxWidth()
                                    .padding(top = dims.layout.loadingTop),
                            )
                        }

                        else -> items(logs, key = { it.id }) { log ->
                            ImportLogCard(
                                log = log,
                                primaryCurrency = uiState.primaryCurrency,
                                canUndo = canWrite,
                                isUndoing = uiState.undoing == log.id,
                                onUndo = { confirmUndo = log.id },
                                // An undone import leaves and the cards below glide up into its place.
                                modifier = listItemMotion(),
                            )
                        }
                    }
                }
            }
        }
    }

    // Shown while the import is still listed (a reload may have dropped it).
    confirmUndo?.let { id -> uiState.logs?.firstOrNull { it.id == id } }?.let { log ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_imports_ui_undo_title),
            confirmText = stringResource(R.string.feature_imports_ui_undo),
            onConfirm = {
                confirmUndo = null
                onUndo(log)
            },
            onDismiss = { confirmUndo = null },
            text = stringResource(R.string.feature_imports_ui_undo_body, log.fileName),
            dismissText = stringResource(R.string.feature_imports_ui_cancel),
            destructive = true,
        )
    }
}

/** One past import: when, which file and format, into which account, how many, and money in and out. */
@Composable
internal fun ImportLogCard(
    log: ImportLog,
    primaryCurrency: String?,
    canUndo: Boolean,
    isUndoing: Boolean,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDateTime(
            FormatStyle.MEDIUM,
            FormatStyle.SHORT
        ).withLocale(locale)
    }
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Text(
                    log.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (log.format.isNotBlank()) StatusBadge(
                    log.format.uppercase(),
                    MaterialTheme.colorScheme.primary
                )
            }
            Text(
                listOf(
                    formatter.format(
                        Instant.ofEpochMilli(log.createdAt).atZone(ZoneId.systemDefault())
                    ),
                    log.accountName
                        ?: stringResource(R.string.feature_imports_ui_history_no_account),
                    pluralStringResource(
                        R.plurals.feature_imports_ui_history_count,
                        log.transactionCount,
                        log.transactionCount
                    ),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val currency = log.currency ?: primaryCurrency
            val credit = moneyOrNull(log.totalCredit, currency)
            val debit = moneyOrNull(log.totalDebit.negate(), currency)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                credit?.let {
                    MoneyText(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecuroTheme.extendedColors.income
                    )
                }
                debit?.let {
                    MoneyText(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecuroTheme.extendedColors.expense
                    )
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    if (isUndoing) {
                        CircularProgressIndicator(
                            Modifier.padding(dims.spacing.s).size(dims.progress.medium),
                            strokeWidth = dims.progress.stroke
                        )
                    } else if (canUndo) {
                        TextButton(onClick = onUndo) {
                            Text(
                                stringResource(R.string.feature_imports_ui_undo),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

/** This file's fixed list rows, by key. */
private enum class ImportHistoryScreenItem(val key: String) {
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
}
