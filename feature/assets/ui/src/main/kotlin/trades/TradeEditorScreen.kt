package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.feature.assets.repositoryapi.TradeKind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.TradeInput
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.messageRes
import com.usesecuro.feature.assets.ui.shared.TradeFormFields
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class TradeEditorUiState(
    val isNew: Boolean,
    val isLoading: Boolean = true,
    val assetName: String = "",
    /** The holding's currency, for the price, fee and total. */
    val currency: String = "",
    /** The buy or sell being edited; `null` for a new one (or one that couldn't be read). */
    val trade: AssetTrade? = null,
    val isSaving: Boolean = false,
    val isDone: Boolean = false,
    val error: AssetsError? = null,
    /** Securo's own words, e.g. why a sell was refused. */
    val errorDetail: String? = null,
)

/** One holding's buy or sell: new when `tradeId` is `null`. Online, like the ledger it changes. */
@HiltViewModel(assistedFactory = TradeEditorViewModel.Factory::class)
internal class TradeEditorViewModel @AssistedInject constructor(
    @Assisted("assetId") private val assetId: String,
    @Assisted("tradeId") private val tradeId: String?,
    private val repository: AssetsRepository,
    private val events: TradeEvents,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("assetId") assetId: String,
            @Assisted("tradeId") tradeId: String?
        ): TradeEditorViewModel
    }

    private val status = MutableStateFlow(TradeEditorUiState(isNew = tradeId == null))
    val uiState: StateFlow<TradeEditorUiState> = status.asStateFlow()

    init {
        viewModelScope.launch {
            val asset = repository.observeAsset(assetId).first()
            val trade = tradeId?.let { id ->
                when (val trades = repository.trades(assetId)) {
                    is AssetsResult.Success -> trades.value.firstOrNull { it.id == id }
                    is AssetsResult.Failure -> {
                        status.update {
                            it.copy(
                                error = trades.error,
                                errorDetail = trades.message
                            )
                        }
                        null
                    }
                }
            }
            status.update {
                it.copy(
                    isLoading = false,
                    assetName = asset?.name ?: trade?.assetName.orEmpty(),
                    currency = asset?.currency?.value ?: trade?.price?.currency?.value.orEmpty(),
                    trade = trade,
                )
            }
        }
    }

    fun save(input: TradeInput) = submit {
        if (tradeId == null) repository.addTrade(
            assetId,
            input
        ) else repository.updateTrade(tradeId, input)
    }

    fun delete() {
        val id = tradeId ?: return
        submit { repository.deleteTrade(id) }
    }

    private fun submit(block: suspend () -> AssetsResult<Unit>) {
        if (status.value.isSaving || status.value.isDone) return
        status.update { it.copy(isSaving = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            when (val result = block()) {
                is AssetsResult.Success -> {
                    events.notifyChanged()
                    status.update { it.copy(isSaving = false, isDone = true) }
                }

                is AssetsResult.Failure -> status.update {
                    it.copy(
                        isSaving = false,
                        error = result.error,
                        errorDetail = result.message
                    )
                }
            }
        }
    }
}

@Composable
internal fun TradeEditorRoute(
    assetId: String,
    tradeId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    viewModel: TradeEditorViewModel = hiltViewModel<TradeEditorViewModel, TradeEditorViewModel.Factory>(
        key = "trade/$assetId/${tradeId.orEmpty()}",
        creationCallback = { factory -> factory.create(assetId, tradeId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) onDone() }
    TradeEditorScreen(
        uiState,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onBack = onBack
    )
}

/** A holding's buy or sell as a pushed form: the holding's name, then the trade's fields, Save and Delete. */
@Composable
internal fun TradeEditorScreen(
    uiState: TradeEditorUiState,
    onSave: (TradeInput) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(
                    when {
                        uiState.isNew -> R.string.feature_assets_ui_new_trade
                        uiState.trade?.kind == TradeKind.SPLIT -> R.string.feature_assets_ui_edit_split
                        else -> R.string.feature_assets_ui_edit_trade
                    },
                ),
                onBack = onBack,
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = dims.layout.formMaxWidth)
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    if (uiState.assetName.isNotBlank()) {
                        Text(uiState.assetName, style = MaterialTheme.typography.titleMedium)
                    }
                    val error =
                        uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
                    if (error != null) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                error,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(dims.spacing.m)
                            )
                        }
                    }
                    // An existing trade that couldn't be read has nothing to edit.
                    if (uiState.isNew || uiState.trade != null) {
                        TradeFormFields(
                            trade = uiState.trade,
                            currency = uiState.currency,
                            onSave = onSave,
                            onDelete = if (uiState.isNew) null else onDelete,
                            enabled = !uiState.isSaving,
                        )
                    }
                }
            }
        }
    }
}
