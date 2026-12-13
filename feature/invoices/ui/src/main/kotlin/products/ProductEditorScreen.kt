package com.usesecuro.feature.invoices.ui.products

import com.usesecuro.core.ui.state.centeredState
import com.usesecuro.core.ui.form.SegmentedLabel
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.recurring.ProblemCard

@Composable
internal fun ProductEditorRoute(
    productId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProductEditorViewModel = hiltViewModel<ProductEditorViewModel, ProductEditorViewModel.Factory>(
        key = productId.orEmpty(),
        creationCallback = { factory -> factory.create(productId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) currentOnDone() }
    ProductEditorScreen(
        uiState = uiState,
        callbacks = ProductCallbacks(
            onFormChange = { edited = true; viewModel.updateForm(it) },
            onEditPrice = viewModel::editPrice,
            onPriceChange = viewModel::updatePrice,
            onSavePrice = viewModel::savePrice,
            onDeletePrice = viewModel::deletePrice,
            onPriceActive = viewModel::setPriceActive,
            onClosePrice = viewModel::closePrice,
            onSave = viewModel::save,
            onActive = viewModel::setActive,
            onDelete = viewModel::delete,
            onAcceptArchive = viewModel::acceptArchiveOffer,
            onDismissArchive = viewModel::dismissArchiveOffer,
        ),
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

/** What the product form can ask for. */
internal class ProductCallbacks(
    val onFormChange: (ProductForm) -> Unit,
    /** Opens the price sheet (`null`: a new price). */
    val onEditPrice: (PriceForm?) -> Unit,
    val onPriceChange: (PriceForm) -> Unit,
    val onSavePrice: () -> Unit,
    val onDeletePrice: (PriceForm) -> Unit,
    val onPriceActive: (String, Boolean) -> Unit,
    val onClosePrice: () -> Unit,
    val onSave: () -> Unit,
    val onActive: (Boolean) -> Unit,
    val onDelete: () -> Unit,
    val onAcceptArchive: () -> Unit,
    val onDismissArchive: () -> Unit,
)

/**
 * A catalog product: name, kind, unit and description, the fiscal references its country asks
 * for, and its prices; Save, then Archive (or Restore) and Delete for a saved one.
 */
@Composable
internal fun ProductEditorScreen(
    uiState: ProductEditorUiState,
    callbacks: ProductCallbacks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val title =
        if (uiState.isNew) R.string.feature_invoices_ui_product_new else R.string.feature_invoices_ui_product_edit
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
                    val canWrite = LocalWorkspaceAccess.current.canWrite
                    ProductFields(uiState, callbacks.onFormChange)
                    FiscalSection(uiState, callbacks.onFormChange)
                    PricesSection(uiState, canWrite, callbacks)
                    Spacer(Modifier.height(dims.spacing.s))
                    uiState.failure?.takeIf { uiState.priceSheet == null }
                        ?.let { ProblemCard(invoicesErrorText(it.error, it.code, it.detail)) }
                    if (canWrite) ProductButtons(uiState, callbacks) else ReadOnlyNotice()
                }
            }
        }
    }
    uiState.priceSheet?.let { PriceSheet(it, uiState, callbacks) }
    if (uiState.archiveOffer != null) {
        val forProduct = uiState.archiveOffer == ArchiveOffer.Product
        SecuroAlertDialog(
            title = stringResource(if (forProduct) R.string.feature_invoices_ui_product_in_use_title else R.string.feature_invoices_ui_price_in_use_title),
            text = stringResource(if (forProduct) R.string.feature_invoices_ui_code_product_in_use else R.string.feature_invoices_ui_code_price_in_use),
            confirmText = stringResource(R.string.feature_invoices_ui_product_archive),
            onConfirm = callbacks.onAcceptArchive,
            onDismiss = callbacks.onDismissArchive,
        )
    }
}

/** Name (takes the keyboard), kind, unit and description. */
@Composable
private fun ProductFields(
    uiState: ProductEditorUiState,
    onFormChange: (ProductForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val form = uiState.form
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
        SecuroTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it.take(MAX_PRODUCT_NAME))) },
            label = { Text(stringResource(R.string.feature_invoices_ui_product_name)) },
            singleLine = true,
            isError = uiState.showErrors && form.name.isBlank(),
            supportingText = if (uiState.showErrors && form.name.isBlank()) ({ Text(stringResource(R.string.feature_invoices_ui_code_name_required)) }) else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ProductKind.entries.forEachIndexed { index, kind ->
                SegmentedButton(
                    selected = form.kind == kind,
                    onClick = { onFormChange(form.copy(kind = kind)) },
                    shape = SegmentedButtonDefaults.itemShape(index, ProductKind.entries.size),
                ) { SegmentedLabel(stringResource(kind.labelRes)) }
            }
        }
        SecuroTextField(
            value = form.unit,
            onValueChange = { onFormChange(form.copy(unit = it.take(MAX_PRODUCT_UNIT))) },
            label = { Text(stringResource(R.string.feature_invoices_ui_unit)) },
            supportingText = { Text(stringResource(R.string.feature_invoices_ui_product_unit_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = form.description,
            onValueChange = { onFormChange(form.copy(description = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_product_description)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Save, then for a saved product Archive or Restore, and Delete (confirmed). */
@Composable
private fun ProductButtons(
    uiState: ProductEditorUiState,
    callbacks: ProductCallbacks,
    modifier: Modifier = Modifier
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val enabled = !uiState.isSaving
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)
    ) {
        Button(onClick = callbacks.onSave, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (uiState.isNew) R.string.feature_invoices_ui_product_create else R.string.feature_invoices_ui_save_changes))
        }
        val product = uiState.product
        if (product != null) {
            OutlinedButton(
                onClick = { callbacks.onActive(!product.active) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(if (product.active) R.string.feature_invoices_ui_product_archive else R.string.feature_invoices_ui_product_restore))
            }
            OutlinedButton(
                onClick = { confirmDelete = true },
                enabled = enabled,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.feature_invoices_ui_delete)) }
        }
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_product_delete_title),
            text = stringResource(R.string.feature_invoices_ui_product_delete_body),
            confirmText = stringResource(R.string.feature_invoices_ui_delete),
            onConfirm = {
                confirmDelete = false
                callbacks.onDelete()
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
        )
    }
}
