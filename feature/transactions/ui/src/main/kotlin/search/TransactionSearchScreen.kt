package com.usesecuro.feature.transactions.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import com.usesecuro.core.designsystem.component.fullLineItem
import com.usesecuro.core.designsystem.component.listColumnGap
import com.usesecuro.core.designsystem.component.listColumns
import com.usesecuro.core.designsystem.component.listSidePadding
import com.usesecuro.core.ui.form.SecuroFilledTextField
import com.usesecuro.core.designsystem.theme.ListMotion
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.ui.transition.isSettledOnScreen
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.ui.category.CategoryListScreen
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.feature.transactions.ui.SelectionActions
import com.usesecuro.feature.transactions.ui.SelectionState
import com.usesecuro.feature.transactions.ui.TransactionRow
import com.usesecuro.feature.transactions.ui.TransactionsSelectionBar
import com.usesecuro.feature.transactions.ui.rememberExportLauncher
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption
import com.usesecuro.feature.transactions.ui.editor.toRuleSource
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.transactions.ui.bulkOutcomeMessage
import kotlinx.coroutines.flow.first

@Composable
internal fun TransactionSearchRoute(
    onOpenTransaction: (String) -> Unit,
    onBack: () -> Unit,
    onCreateRule: ((RuleFromTransaction) -> Unit)? = null,
    openOnly: SearchOnly? = null,
    viewModel: TransactionSearchViewModel = hiltViewModel(),
) {
    viewModel.openOnly(openOnly)
    val query by viewModel.query.collectAsStateWithLifecycle()
    val only by viewModel.only.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val selection by viewModel.selection.state.collectAsStateWithLifecycle()
    val categories by viewModel.categoryOptions.collectAsStateWithLifecycle()
    val groups by viewModel.groupOptions.collectAsStateWithLifecycle()
    val exportLauncher = rememberExportLauncher(viewModel.selection::export)
    val actions = remember(onCreateRule, exportLauncher) {
        val processor = viewModel.selection
        SelectionActions(
            onToggle = processor::toggle,
            onSelectAll = { viewModel.results.value?.let { processor.selectAll(it.transactions) } },
            onClear = processor::clear,
            onSetCategory = processor::setCategory,
            onAddTags = processor::addTags,
            onRemoveTags = processor::removeTags,
            onMarkPosted = processor::markPosted,
            onDelete = processor::delete,
            onAddToGroup = processor::addToGroup,
            onLinkTransfer = processor::linkAsTransfer,
            onLinkWith = processor::linkWith,
            onCreateCounterpart = processor::createCounterpart,
            onExport = exportLauncher,
            onCreateRule = onCreateRule?.let { open ->
                { transaction ->
                    processor.clear()
                    open(transaction.toRuleSource())
                }
            },
            onDismissOutcome = processor::dismissOutcome,
        )
    }
    TransactionSearchScreen(
        query = query,
        results = results,
        onQueryChange = viewModel::onQueryChange,
        onSearchServer = viewModel::searchServer,
        onOpenTransaction = onOpenTransaction,
        onDiscard = viewModel::discardLocalChanges,
        onBack = onBack,
        selection = selection,
        categories = categories,
        groups = groups,
        selectionActions = actions,
        only = only,
        onClearOnly = viewModel::clearOnly,
        onSetCategory = viewModel::setCategory,
    )
}

/** Full-screen search, like the currency list: Back, the search field in the top bar, results below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionSearchScreen(
    query: String,
    results: SearchResults?,
    onQueryChange: (String) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSearchServer: () -> Unit = {},
    selection: SelectionState = SelectionState(),
    categories: List<CategoryOption> = emptyList(),
    groups: List<SplitGroupOption> = emptyList(),
    selectionActions: SelectionActions = SelectionActions(),
    only: SearchOnly? = null,
    onClearOnly: () -> Unit = {},
    onSetCategory: (transactionId: String, categoryId: String) -> Unit = { _, _ -> },
) {
    val dims = MaterialTheme.dims
    // The uncategorized row whose category picker is open, if any.
    var categorizing by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val outcomeText = selection.outcome?.let { bulkOutcomeMessage(it) }
    LaunchedEffect(outcomeText) {
        if (outcomeText != null) {
            snackbarHostState.showSnackbar(outcomeText)
            selectionActions.onDismissOutcome()
        }
    }
    // Viewers can't change transactions, so there's no multi-select.
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val selecting = selection.isSelecting && canWrite
    BackHandler(enabled = selecting, onBack = selectionActions.onClear)
    // Once only: the search field comes back after a selection ends, without the keyboard.
    var focused by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
        topBar = {
            if (selecting) {
                TransactionsSelectionBar(
                    selection = selection,
                    categories = categories,
                    actions = selectionActions,
                    groups = groups
                )
            } else {
                SecuroTopAppBar(
                    title = {
                        // The keyboard opens once the screen has finished sliding in: opening it during
                        // the transition resizes the window under both screens.
                        val focusRequester = remember { FocusRequester() }
                        val transition = LocalNavAnimatedContentScope.current.transition
                        LaunchedEffect(transition) {
                            // Opened to show a list, not to type: no keyboard over it.
                            if (focused || only != null) return@LaunchedEffect
                            snapshotFlow { transition.isSettledOnScreen }.first { it }
                            focusRequester.requestFocus()
                            focused = true
                        }
                        SecuroFilledTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            placeholder = { Text(stringResource(R.string.feature_transactions_ui_search)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            // The keyboard's search key also asks Securo, beyond the device.
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    onSearchServer()
                                },
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    },
                    onBack = onBack,
                    actions = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.feature_transactions_ui_search_clear)
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            if (results == null) {
                ShimmerList()
            } else {
                // One column of rows on phones; two columns of cards on wide windows (a tablet in
                // landscape), centered, as the app's other lists.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                val columns = dims.listColumns(maxWidth)
                val side = dims.listSidePadding(maxWidth, columns)
                val gap = dims.listColumnGap(columns)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = side, end = side, bottom = dims.spacing.l),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    // Opened for flagged rows: the chip names the list, and turns it off. The list of
                    // rows with no category (from Home's "Needs attention") says so on every row.
                    if (only == SearchOnly.FLAGGED) {
                        fullLineItem(key = "only", contentType = "only") {
                            FilterChip(
                                selected = true,
                                onClick = onClearOnly,
                                label = {
                                    Text(
                                        stringResource(
                                            when (only) {
                                                SearchOnly.FLAGGED -> R.string.feature_transactions_ui_flagged
                                                SearchOnly.UNCATEGORIZED -> R.string.feature_transactions_ui_uncategorized
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    fullLineItem(key = TransactionSearchScreenItem.COUNT.key, contentType = "count") {
                        val text = when {
                            results.transactions.isNotEmpty() ->
                                pluralStringResource(
                                    R.plurals.feature_transactions_ui_search_count,
                                    results.transactions.size,
                                    results.transactions.size
                                )

                            results.onDevice == 0 -> stringResource(R.string.feature_transactions_ui_search_none_on_device)
                            else -> stringResource(
                                R.string.feature_transactions_ui_search_no_match,
                                query.trim()
                            )
                        }
                        if (results.transactions.isEmpty()) {
                            Message(text)
                        } else {
                            Text(
                                text,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = dims.spacing.l,
                                        vertical = dims.spacing.s
                                    ),
                            )
                        }
                    }
                    items(
                        results.transactions,
                        key = { it.id },
                        contentType = { "transaction" }) { transaction ->
                        TransactionRow(
                            transaction = transaction,
                            onClick = {
                                when {
                                    !selecting -> onOpenTransaction(transaction.id)
                                    !transaction.isShared -> selectionActions.onToggle(transaction)
                                }
                            },
                            onDiscard = { onDiscard(transaction.id) },
                            // Results narrow as the query grows: rows leave and close ranks
                            // instead of the list redrawing in one jump.
                            // and the transaction's form grows out of its row (not while selecting).
                            modifier = Modifier.animateItem(ListMotion.fadeIn, ListMotion.placement, ListMotion.fadeOut)
                                .then(containerTransformSource(ContainerTransform.transaction(transaction.id), enabled = !selecting)),
                            showDate = true,
                            selecting = selecting,
                            selected = selecting && transaction.id in selection.selected,
                            onLongClick = { selectionActions.onToggle(transaction) }.takeIf { canWrite && !transaction.isShared },
                            // In the list of rows with no category, each one gets it in place, as on Home's chart.
                            onSetCategory = { categorizing = transaction.id }.takeIf {
                                only == SearchOnly.UNCATEGORIZED && canWrite && !selecting && !transaction.isShared
                            },
                            asCard = columns > 1,
                        )
                    }
                    if (query.isNotBlank() && !selecting) {
                        // Follows the rows above it instead of jumping over them (moving).
                        fullLineItem(key = TransactionSearchScreenItem.SERVER.key, contentType = "server", moving = true) {
                            ServerSearchFooter(
                                server = results.server,
                                query = query.trim(),
                                onSearch = onSearchServer,
                            )
                        }
                    }
                }
                }
            }
        }
    }
    categorizing?.let { id ->
        CategoryListScreen(
            selectedId = null,
            options = categories,
            onSelect = { option ->
                categorizing = null
                option?.let { onSetCategory(id, it.id) }
            },
            onDismiss = { categorizing = null },
            searchHint = stringResource(R.string.feature_transactions_ui_category_search),
            emptyText = stringResource(R.string.feature_transactions_ui_category_none),
            title = stringResource(R.string.feature_transactions_ui_set_category),
        )
    }
}

@Composable
private fun Message(text: String) {
    val dims = MaterialTheme.dims
    Column(
        Modifier
            .fillMaxWidth()
            .padding(dims.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** This file's fixed list rows, by key. */
private enum class TransactionSearchScreenItem(val key: String) {
    COUNT("count"),
    SERVER("server"),
}
