package com.usesecuro.feature.imports.ui

import androidx.compose.runtime.ReadOnlyComposable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.account.AccountPicker
import com.usesecuro.core.ui.category.CategoryListScreen
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.imports.repositoryapi.StatementPreview

@Composable
internal fun StatementImportRoute(
    accountId: String?,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatementImportViewModel = hiltViewModel<StatementImportViewModel, StatementImportViewModel.Factory>(
        key = "statement-import-$accountId",
        creationCallback = { factory -> factory.create(accountId) },
    ),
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
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME_TYPE)) { uri ->
            uri?.let { viewModel.saveTemplate(it.toString()) }
        }
    val readWithAi =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { viewModel.readWithAi(it.toString()) }
        }
    StatementImportScreen(
        uiState = uiState,
        actions = StatementImportActions(
            onPickFile = { pickFile.launch(StatementMimeTypes) },
            onReadWithAi = { readWithAi.launch(AI_STATEMENT_MIME_TYPES) },
            onSaveTemplate = { saveTemplate.launch(TEMPLATE_NAME) },
            onSelectAccount = viewModel::selectAccount,
            onSelectDateFormat = viewModel::selectDateFormat,
            onFlipAmount = viewModel::setFlipAmount,
            onSplitColumns = viewModel::setSplitColumns,
            onInflowColumn = viewModel::selectInflowColumn,
            onOutflowColumn = viewModel::selectOutflowColumn,
            onMapColumn = viewModel::mapColumn,
            onDetectDuplicates = viewModel::setDetectDuplicates,
            onRetry = viewModel::retryPreview,
            onToggleRow = viewModel::toggleRow,
            onSetShownIncluded = viewModel::setVisibleIncluded,
            onChooseCategory = viewModel::chooseCategory,
            onSearch = viewModel::search,
            onFilterCategory = viewModel::filterCategory,
            onFilterInclusion = viewModel::filterInclusion,
            onImport = viewModel::import,
            onDismissMessage = viewModel::dismissMessage,
            onStartOver = viewModel::startOver,
        ),
        onOpenHistory = onOpenHistory,
        onBack = onBack,
        modifier = modifier,
    )
}

private const val CSV_MIME_TYPE = "text/csv"
private const val TEMPLATE_NAME = "securo-import-template.csv"

/** AI reads a PDF statement or a photo of one. */
private val AI_STATEMENT_MIME_TYPES = arrayOf("application/pdf", "image/*")

/** What the import screen can ask for. */
internal class StatementImportActions(
    val onPickFile: () -> Unit = {},
    /** Securo 0.22: read a PDF or photo statement with the workspace's LLM. */
    val onReadWithAi: () -> Unit = {},
    val onSaveTemplate: () -> Unit = {},
    val onSelectAccount: (String) -> Unit = {},
    val onSelectDateFormat: (String?) -> Unit = {},
    val onFlipAmount: (Boolean) -> Unit = {},
    val onSplitColumns: (Boolean) -> Unit = {},
    val onInflowColumn: (String?) -> Unit = {},
    val onOutflowColumn: (String?) -> Unit = {},
    val onMapColumn: (String, String?) -> Unit = { _, _ -> },
    val onDetectDuplicates: (Boolean) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onToggleRow: (Int) -> Unit = {},
    val onSetShownIncluded: (Boolean) -> Unit = {},
    val onChooseCategory: (Int, String?) -> Unit = { _, _ -> },
    val onSearch: (String) -> Unit = {},
    val onFilterCategory: (CategoryFilter) -> Unit = {},
    val onFilterInclusion: (InclusionFilter) -> Unit = {},
    val onImport: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    /** After an import: drop the file and the rows. */
    val onStartOver: () -> Unit = {},
)

@Composable
internal fun StatementImportScreen(
    uiState: StatementImportUiState,
    actions: StatementImportActions,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { importMessageText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            actions.onDismissMessage()
        }
    }
    // The row whose category is being picked, and whether the category filter's list is open.
    var categoryForRow by rememberSaveable { mutableStateOf<Int?>(null) }
    var pickingFilter by rememberSaveable { mutableStateOf(false) }
    var showFailedRows by rememberSaveable { mutableStateOf(false) }
    val preview = uiState.preview

    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_imports_ui_title),
                onBack = onBack
            ) {
                IconButton(onClick = onOpenHistory) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = stringResource(R.string.feature_imports_ui_history)
                    )
                }
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
        bottomBar = {
            if (uiState.canWrite && preview != null && preview.rows.isNotEmpty()) ImportBar(
                uiState,
                actions.onImport
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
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
                item(key = StatementImportScreenItem.START.key) {
                    StartSection(
                        uiState,
                        actions,
                        onOpenHistory
                    )
                }
                uiState.file?.let { file ->
                    item(key = StatementImportScreenItem.SUMMARY.key) {
                        SummaryCard(
                            file,
                            preview,
                            isReading = uiState.isPreviewing
                        )
                    }
                }
                uiState.previewError?.let { error ->
                    item(key = StatementImportScreenItem.ERROR.key) {
                        ErrorState(
                            message = importsErrorText(
                                error,
                                uiState.previewErrorDetail
                            ), onRetry = actions.onRetry
                        )
                    }
                }
                if (preview != null) previewItems(
                    uiState,
                    preview,
                    actions,
                    onShowFailedRows = { showFailedRows = true },
                    onPickCategory = { categoryForRow = it },
                    onPickFilter = { pickingFilter = true })
            }
        }
    }

    categoryForRow?.let { index ->
        // A new preview may have fewer rows: then there's nothing to pick for.
        val row = preview?.rows?.getOrNull(index)
        if (row != null) {
            CategoryListScreen(
                selectedId = uiState.review.categoryOf(index, row),
                options = uiState.categories,
                onSelect = { option ->
                    actions.onChooseCategory(index, option?.id)
                    categoryForRow = null
                },
                onDismiss = { categoryForRow = null },
                searchHint = stringResource(R.string.feature_imports_ui_category_search),
                emptyText = stringResource(R.string.feature_imports_ui_category_no_match),
                title = stringResource(R.string.feature_imports_ui_category_title),
                allLabel = stringResource(R.string.feature_imports_ui_no_category),
            )
        }
    }
    if (pickingFilter) {
        CategoryListScreen(
            selectedId = (uiState.review.categoryFilter as? CategoryFilter.Of)?.categoryId,
            options = uiState.categories,
            onSelect = { option ->
                actions.onFilterCategory(option?.let { CategoryFilter.Of(it.id) }
                    ?: CategoryFilter.All)
                pickingFilter = false
            },
            onDismiss = { pickingFilter = false },
            searchHint = stringResource(R.string.feature_imports_ui_category_search),
            emptyText = stringResource(R.string.feature_imports_ui_category_no_match),
            title = stringResource(R.string.feature_imports_ui_filter_category),
            allLabel = stringResource(R.string.feature_imports_ui_all_categories),
        )
    }
    if (showFailedRows && preview != null) FailedRowsSheet(
        preview.failedRows,
        onDismiss = { showFailedRows = false })
    uiState.outcome?.let {
        OutcomeDialog(
            outcome = it,
            onDone = {
                actions.onStartOver()
                onBack()
            },
            onViewHistory = {
                actions.onStartOver()
                onOpenHistory()
            },
        )
    }
}

/** The intro, the file buttons (writers) or the read-only notice (viewers), and the file's problem. */
@Composable
private fun StartSection(
    uiState: StatementImportUiState,
    actions: StatementImportActions,
    onOpenHistory: () -> Unit
) {
    val dims = MaterialTheme.dims
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Text(
            stringResource(R.string.feature_imports_ui_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (uiState.canWrite) {
            val pickText =
                if (uiState.file == null) R.string.feature_imports_ui_pick else R.string.feature_imports_ui_pick_another
            if (uiState.file == null) {
                Button(
                    onClick = actions.onPickFile,
                    enabled = !uiState.isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(pickText)) }
            } else {
                OutlinedButton(
                    onClick = actions.onPickFile,
                    enabled = !uiState.isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(pickText)) }
            }
            // Securo 0.22: read a PDF or photo statement with the LLM (a file the CSV/OFX parser can't).
            if (uiState.aiAvailable && uiState.file == null) {
                OutlinedButton(
                    onClick = actions.onReadWithAi,
                    enabled = !uiState.isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.feature_imports_ui_read_ai)) }
            }
            // As wide as the button above and centered under it: a start-aligned text button sat
            // indented by its own padding, out of line with the text and the button.
            TextButton(onClick = actions.onSaveTemplate, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_imports_ui_template))
            }
        } else {
            ReadOnlyNotice()
            OutlinedButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.feature_imports_ui_history)
                )
            }
        }
        uiState.fileProblem?.let { problem ->
            Text(
                statementProblemText(problem),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** Everything that follows a preview: the account, options, warnings and the review list. */
private fun LazyListScope.previewItems(
    uiState: StatementImportUiState,
    preview: StatementPreview,
    actions: StatementImportActions,
    onShowFailedRows: () -> Unit,
    onPickCategory: (Int) -> Unit,
    onPickFilter: () -> Unit,
) {
    if (uiState.canWrite) {
        item(key = StatementImportScreenItem.ACCOUNT.key) {
            AccountPicker(
                selectedId = uiState.accountId,
                options = uiState.accounts,
                onSelect = { actions.onSelectAccount(it.id) },
                label = stringResource(R.string.feature_imports_ui_account),
                supportingText = { Text(stringResource(R.string.feature_imports_ui_account_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (uiState.showsOptions) item(key = StatementImportScreenItem.OPTIONS.key) {
        OptionsCard(
            uiState,
            actions
        )
    }
    preview.parseError?.let { error ->
        item(key = StatementImportScreenItem.MAPPING_NEEDED.key) {
            NoticeCard(
                stringResource(R.string.feature_imports_ui_mapping_needed),
                detail = error
            )
        }
    }
    if (preview.failedRows.isNotEmpty()) {
        item(key = StatementImportScreenItem.FAILED.key) {
            NoticeCard(
                text = pluralStringResource(
                    R.plurals.feature_imports_ui_failed_rows,
                    preview.failedRows.size,
                    preview.failedRows.size
                ),
                actionText = stringResource(R.string.feature_imports_ui_failed_details),
                onAction = onShowFailedRows,
            )
        }
    }
    if (preview.rows.isEmpty()) {
        if (preview.parseError == null && uiState.previewError == null && !uiState.isPreviewing) {
            item(key = StatementImportScreenItem.NO_ROWS.key) {
                Text(
                    stringResource(R.string.feature_imports_ui_no_rows),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        return
    }
    item(key = StatementImportScreenItem.REVIEW.key) {
        ReviewHeader(
            uiState,
            preview,
            actions,
            onPickFilter
        )
    }
    val visible = uiState.review.visibleIndices(preview.rows)
    if (visible.isEmpty()) {
        item(key = StatementImportScreenItem.NO_MATCH.key) {
            Text(
                stringResource(R.string.feature_imports_ui_no_match),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    items(visible, key = { "row-$it" }) { index ->
        ReviewRow(
            row = preview.rows[index],
            included = uiState.review.isIncluded(index),
            categoryId = uiState.review.categoryOf(index, preview.rows[index]),
            categories = uiState.categories,
            fallbackCurrency = uiState.accountCurrency,
            enabled = uiState.canWrite && !uiState.isImporting,
            onToggle = { actions.onToggleRow(index) },
            onPickCategory = { onPickCategory(index) },
        )
    }
}

/** "Import N transactions" under the list, with progress while it runs. */
@Composable
private fun ImportBar(uiState: StatementImportUiState, onImport: () -> Unit) {
    val dims = MaterialTheme.dims
    Surface(tonalElevation = dims.layout.floatingNavBarTonalElevation) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
        ) {
            if (uiState.isImporting) LinearProgressIndicator(
                Modifier.fillMaxWidth().padding(bottom = dims.spacing.s)
            )
            Button(
                onClick = onImport,
                enabled = uiState.canImport,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (uiState.isImporting) {
                        stringResource(R.string.feature_imports_ui_importing)
                    } else {
                        pluralStringResource(
                            R.plurals.feature_imports_ui_import,
                            uiState.includedCount,
                            uiState.includedCount
                        )
                    },
                )
            }
        }
    }
}

@Composable
@ReadOnlyComposable
private fun importMessageText(message: ImportMessage): String = when (message) {
    is ImportMessage.Failed -> importsErrorText(message.error, message.detail)
    ImportMessage.TemplateSaved -> stringResource(R.string.feature_imports_ui_template_saved)
    is ImportMessage.TemplateProblem -> fileProblemText(message.problem)
}

/** This file's fixed list rows, by key. */
private enum class StatementImportScreenItem(val key: String) {
    START("start"),
    SUMMARY("summary"),
    ERROR("error"),
    ACCOUNT("account"),
    OPTIONS("options"),
    MAPPING_NEEDED("mapping-needed"),
    FAILED("failed"),
    NO_ROWS("no-rows"),
    REVIEW("review"),
    NO_MATCH("no-match"),
}
