package com.usesecuro.feature.assets.ui.importing

import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.assets.repositoryapi.ImportFields
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.messageRes

@Composable
internal fun AssetImportRoute(
    onDone: () -> Unit,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AssetImportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val canWrite = LocalWorkspaceAccess.current.canWrite
    LaunchedEffect(canWrite) { viewModel.setCanWrite(canWrite) }
    val pickFile =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                viewModel.pickFile(it.toString())
            }
        }
    val saveTemplate =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            uri?.let {
                viewModel.saveTemplate(it.toString())
            }
        }
    AssetImportScreen(
        uiState = uiState,
        onPickFile = { pickFile.launch(BrokerFileMimeTypes) },
        onSaveTemplate = { saveTemplate.launch(TEMPLATE_NAME) },
        onSelectWallet = viewModel::selectWallet,
        onSelectDateFormat = viewModel::selectDateFormat,
        onMapColumn = viewModel::mapColumn,
        onPreview = viewModel::preview,
        onImport = viewModel::import,
        onDismissMessage = viewModel::dismissMessage,
        onDone = onDone,
        onOpenHistory = {
            // After an import the screen starts over, so Back from the history shows a fresh one.
            viewModel.clearResult()
            onOpenHistory()
        },
        onBack = onBack,
        modifier = modifier,
    )
}

internal const val TEMPLATE_NAME = "securo-assets-template.csv"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssetImportScreen(
    uiState: AssetImportUiState,
    onPickFile: () -> Unit,
    onSaveTemplate: () -> Unit,
    onSelectWallet: (String?) -> Unit,
    onSelectDateFormat: (String?) -> Unit,
    onMapColumn: (String, String?) -> Unit,
    onPreview: () -> Unit,
    onImport: () -> Unit,
    onDismissMessage: () -> Unit,
    onDone: () -> Unit,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = when {
        uiState.templateSaved -> stringResource(R.string.feature_assets_ui_template_saved)
        uiState.templateProblem != null -> fileProblemText(uiState.templateProblem)
        uiState.errorDetail != null -> uiState.errorDetail
        uiState.error != null -> stringResource(uiState.error.messageRes)
        else -> null
    }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_assets_ui_import_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenHistory) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = stringResource(R.string.feature_assets_ui_import_history)
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = dims.layout.formMaxWidth).fillMaxSize()
                    .verticalScroll(rememberScrollState()).padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                Text(
                    stringResource(R.string.feature_assets_ui_import_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!uiState.canWrite) {
                    ReadOnlyNotice(Modifier.fillMaxWidth())
                } else {
                    TextButton(onClick = onSaveTemplate) { Text(stringResource(R.string.feature_assets_ui_template)) }
                    DropdownField(
                        label = stringResource(R.string.feature_assets_ui_wallet),
                        selectedId = uiState.walletId ?: NONE,
                        options = listOf(
                            DropdownOption(
                                NONE,
                                stringResource(R.string.feature_assets_ui_no_wallet)
                            )
                        ) + uiState.wallets.map { DropdownOption(it.id, it.name) },
                        onSelect = { onSelectWallet(it.takeIf { id -> id != NONE }) },
                        supportingText = { Text(stringResource(R.string.feature_assets_ui_import_wallet_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownField(
                        label = stringResource(R.string.feature_assets_ui_date_format),
                        selectedId = uiState.dateFormat ?: NONE,
                        options = ImportDateFormats.map {
                            DropdownOption(
                                it ?: NONE,
                                it ?: stringResource(R.string.feature_assets_ui_date_format_auto)
                            )
                        },
                        onSelect = { onSelectDateFormat(it.takeIf { format -> format != NONE }) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = onPickFile,
                        enabled = !uiState.isWorking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            uiState.fileName
                                ?: stringResource(R.string.feature_assets_ui_choose_file)
                        )
                    }
                    uiState.fileProblem?.let { problem ->
                        Text(
                            fileProblemText(problem, BROKER_FILE_LIMIT_BYTES),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (uiState.isWorking) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
                        ) {
                            CircularProgressIndicator(strokeWidth = dims.progress.stroke)
                            Text(
                                stringResource(R.string.feature_assets_ui_import_working),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    uiState.preview?.let { preview ->
                        val parseError = preview.parseError
                        if (parseError != null && preview.csvColumns.isNotEmpty()) {
                            MappingCard(
                                preview.csvColumns,
                                uiState.mapping,
                                onMapColumn,
                                onPreview,
                                enabled = !uiState.isWorking
                            )
                        } else if (parseError != null) {
                            Text(
                                parseError,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Summary(
                            preview.orders.size,
                            preview.holdingsCreated,
                            preview.holdingsMatched,
                            preview.skipped
                        )
                        if (preview.errors.isNotEmpty()) RowErrors(preview.errors)
                        if (preview.warnings.isNotEmpty()) Warnings(preview.warnings)
                        if (preview.orders.isNotEmpty()) {
                            Text(
                                stringResource(R.string.feature_assets_ui_orders),
                                style = MaterialTheme.typography.titleSmall
                            )
                            preview.orders.take(MAX_SHOWN).forEach { OrderRow(it) }
                            if (preview.orders.size > MAX_SHOWN) {
                                val moreOrders = preview.orders.size - MAX_SHOWN
                                Text(
                                    pluralStringResource(
                                        R.plurals.feature_assets_ui_more_orders,
                                        moreOrders,
                                        moreOrders
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onImport,
                                enabled = !uiState.isWorking,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    pluralStringResource(
                                        R.plurals.feature_assets_ui_import_orders,
                                        preview.orders.size,
                                        preview.orders.size
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    uiState.result?.let { result ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_assets_ui_import_done),
            confirmText = stringResource(R.string.feature_assets_ui_done),
            onConfirm = onDone,
            onDismiss = onDone,
            text = pluralStringResource(
                R.plurals.feature_assets_ui_imported,
                result.imported,
                result.imported
            ) + "\n" +
                    stringResource(
                        R.string.feature_assets_ui_import_holdings,
                        result.holdingsCreated,
                        result.holdingsMatched
                    ) +
                    (if (result.skipped > 0) "\n" + pluralStringResource(
                        R.plurals.feature_assets_ui_skipped,
                        result.skipped,
                        result.skipped
                    ) else ""),
            dismissText = null,
        )
    }
}

internal const val NONE = "none"
internal const val MAX_SHOWN = 50

@Composable
private fun MappingCard(
    columns: List<String>,
    mapping: Map<String, String>,
    onMap: (String, String?) -> Unit,
    onPreview: () -> Unit,
    enabled: Boolean
) {
    val dims = MaterialTheme.dims
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_assets_ui_mapping_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                stringResource(R.string.feature_assets_ui_mapping_body),
                style = MaterialTheme.typography.bodySmall
            )
            ImportFields.forEachIndexed { index, field ->
                DropdownField(
                    label = field.replace('_', ' ') + if (index < REQUIRED_FIELDS) " *" else "",
                    selectedId = mapping[field] ?: NONE,
                    options = listOf(
                        DropdownOption(
                            NONE,
                            stringResource(R.string.feature_assets_ui_not_in_file)
                        )
                    ) + columns.map { DropdownOption(it, it) },
                    onSelect = { onMap(field, it.takeIf { column -> column != NONE }) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Button(
                onClick = onPreview,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_assets_ui_try_again)) }
        }
    }
}

internal const val REQUIRED_FIELDS = 4
