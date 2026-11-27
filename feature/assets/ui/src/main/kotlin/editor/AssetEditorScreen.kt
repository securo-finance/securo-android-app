package com.usesecuro.feature.assets.ui.editor

import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.feature.assets.repositoryapi.MarketSymbol
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.WalletColors
import com.usesecuro.feature.assets.ui.shared.WalletDialog
import com.usesecuro.feature.assets.ui.shared.WalletEdit

@Composable
internal fun AssetEditorRoute(
    assetId: String?,
    groupId: String?,
    onDone: () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AssetEditorViewModel = hiltViewModel<AssetEditorViewModel, AssetEditorViewModel.Factory>(
        key = assetId ?: "new-${groupId.orEmpty()}",
        creationCallback = { factory -> factory.create(assetId, groupId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val symbols by viewModel.symbols.results.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    val currentOnDeleted by rememberUpdatedState(onDeleted)
    LaunchedEffect(uiState.isDone, uiState.isDeleted) {
        if (uiState.isDone) currentOnDone()
        if (uiState.isDeleted) currentOnDeleted()
    }
    AssetEditorScreen(
        uiState = uiState,
        onFormChange = viewModel::onFormChange,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onBack = onBack,
        modifier = modifier,
        market = MarketCallbacks(symbols, viewModel::onTickerChange, viewModel::pickSymbol),
        onCreateWallet = viewModel::createWallet,
    )
}

/** The ticker search of a new market-priced holding. */
internal class MarketCallbacks(
    val symbols: List<MarketSymbol> = emptyList(),
    val onTickerChange: (String) -> Unit = {},
    val onPick: (MarketSymbol) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssetEditorScreen(
    uiState: AssetEditorUiState,
    onFormChange: (AssetForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    market: MarketCallbacks = MarketCallbacks(),
    onCreateWallet: (String, String) -> Unit = { _, _ -> },
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var newWallet by rememberSaveable { mutableStateOf(false) }
    // Back with something typed asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    val hasChanges = uiState.hasChanges && !uiState.isDone
    DiscardChangesGuard(discard, hasChanges, onDiscard = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_assets_ui_new_title else R.string.feature_assets_ui_edit_title),
                onBack = { discard.leave(hasChanges, onBack) },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                EditorContent(
                    uiState,
                    onFormChange,
                    onSave,
                    onDelete = { confirmDelete = true },
                    market = market,
                    onNewWallet = { newWallet = true }
                )
            }
        }
    }
    if (newWallet) {
        WalletDialog(
            initial = WalletEdit(null, "", WalletColors.first()),
            onSave = { name, color ->
                newWallet = false
                onCreateWallet(name, color)
            },
            onDismiss = { newWallet = false },
        )
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_assets_ui_delete_title),
            confirmText = stringResource(R.string.feature_assets_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(R.string.feature_assets_ui_delete_body, uiState.form.name),
            dismissText = stringResource(R.string.feature_assets_ui_cancel),
            destructive = true,
        )
    }
}
