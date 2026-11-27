package com.usesecuro.feature.invoices.ui.products

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.invoices.repositoryapi.FiscalProductField
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.editor.SaveFailure
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Securo refused a delete because invoices name it: archiving is offered instead. */
internal sealed interface ArchiveOffer {
    data object Product : ArchiveOffer

    data class Price(val priceId: String) : ArchiveOffer
}

@Immutable
internal data class ProductEditorUiState(
    val form: ProductForm = ProductForm(),
    val isNew: Boolean,
    val isLoading: Boolean = true,
    val product: Product? = null,
    /** A new product's prices (sent with it); an existing product's come from [product]. */
    val draftPrices: List<PriceForm> = emptyList(),
    /** The price being edited in the sheet. */
    val priceSheet: PriceForm? = null,
    val fields: List<FiscalProductField> = emptyList(),
    val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
    val primaryCurrency: String? = null,
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val showPriceErrors: Boolean = false,
    val failure: SaveFailure? = null,
    val archiveOffer: ArchiveOffer? = null,
    val loadError: InvoicesError? = null,
    val isDone: Boolean = false,
) {
    /** The prices listed: the draft's, or Securo's. */
    val prices: List<PriceForm>
        get() = product?.prices?.mapIndexed { index, price -> PriceForm.from(price, index) } ?: draftPrices

    val nextPriceKey: Int get() = (prices.maxOfOrNull { it.key } ?: -1) + 1
}

/**
 * A catalog product: name, kind, unit, description, the fiscal references the workspace's
 * country asks for, and its prices. A new product's prices go with it; an existing one's change
 * one at a time. A product or price invoices name can't be deleted: archiving is offered instead.
 */
@HiltViewModel(assistedFactory = ProductEditorViewModel.Factory::class)
internal class ProductEditorViewModel @AssistedInject constructor(
    @Assisted private val productId: String?,
    private val repository: ProductsRepository,
    private val events: InvoiceEvents,
    authRepository: AuthRepository,
    accountsRepository: AccountsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(productId: String?): ProductEditorViewModel
    }

    private val _uiState = MutableStateFlow(ProductEditorUiState(isNew = productId == null))
    val uiState: StateFlow<ProductEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val currencies = async { authRepository.supportedCurrencies() }
            val fields = async { repository.productFields() }
            val product = productId?.let { id -> async { repository.product(id) } }
            val primary = accountsRepository.primaryCurrency.first()?.value
            val loaded = product?.await()
            _uiState.update { state ->
                var next = state.copy(isLoading = false, primaryCurrency = primary, currencies = currencies.await().ifEmpty { SupportedCurrency.Defaults })
                (fields.await() as? InvoicesResult.Success)?.let { next = next.copy(fields = it.value) }
                when (loaded) {
                    null -> next
                    is InvoicesResult.Success -> next.copy(product = loaded.value, form = ProductForm.from(loaded.value))
                    is InvoicesResult.Failure -> next.copy(loadError = loaded.error)
                }
            }
        }
    }

    fun updateForm(form: ProductForm) = _uiState.update { it.copy(form = form, failure = null) }

    /** Opens the price sheet: [price] to edit, or `null` for a new one in the primary currency. */
    fun editPrice(price: PriceForm?) = _uiState.update { state ->
        state.copy(
            priceSheet = price ?: PriceForm(key = state.nextPriceKey, currency = state.primaryCurrency ?: DEFAULT_CURRENCY),
            showPriceErrors = false,
            failure = null,
        )
    }

    fun updatePrice(price: PriceForm) = _uiState.update { it.copy(priceSheet = price, failure = null) }

    fun closePrice() = _uiState.update { it.copy(priceSheet = null, showPriceErrors = false) }

    /** Keeps the sheet's price: in the draft for a new product, else sent to Securo at once. */
    fun savePrice() {
        val state = _uiState.value
        val price = state.priceSheet ?: return
        if (price.firstError() != null) return _uiState.update { it.copy(showPriceErrors = true) }
        val product = state.product
        if (product == null) {
            val others = state.draftPrices.filterNot { it.key == price.key }
            return _uiState.update { it.copy(draftPrices = (others + price).sortedBy { row -> row.key }, priceSheet = null) }
        }
        productCall {
            val id = price.id
            if (id == null) repository.addPrice(product.id, price.toInput()) else repository.updatePrice(product.id, id, price.toInput())
        }
    }

    /** Removes a price: from the draft, or from Securo (one invoices used is offered for archiving instead). */
    fun deletePrice(price: PriceForm) {
        val state = _uiState.value
        val product = state.product
        val id = price.id
        if (product == null || id == null) {
            return _uiState.update { it.copy(draftPrices = it.draftPrices.filterNot { row -> row.key == price.key }, priceSheet = null) }
        }
        productCall(offerOnInUse = ArchiveOffer.Price(id)) { repository.deletePrice(product.id, id) }
    }

    /** Archives or brings back a price of a saved product. */
    fun setPriceActive(priceId: String, active: Boolean) {
        val product = _uiState.value.product ?: return
        productCall { repository.setPriceActive(product.id, priceId, active) }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.isLoading || state.isDone) return
        if (state.form.name.isBlank()) return _uiState.update { it.copy(showErrors = true) }
        _uiState.update { it.copy(isSaving = true, showErrors = true, failure = null) }
        viewModelScope.launch {
            val input = state.form.toInput()
            val result = when (val product = state.product) {
                null -> repository.create(input, state.draftPrices.map { it.toInput() })
                else -> repository.update(product.id, input)
            }
            when (result) {
                is InvoicesResult.Success -> {
                    events.notifyProductsChanged()
                    _uiState.update { it.copy(isSaving = false, isDone = true) }
                }
                is InvoicesResult.Failure -> failed(result)
            }
        }
    }

    /** Archives the product (gone from pickers, still on invoices) or brings it back; the screen closes. */
    fun setActive(active: Boolean) {
        val product = _uiState.value.product ?: return
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, failure = null, archiveOffer = null) }
        viewModelScope.launch {
            when (val result = repository.setActive(product.id, active)) {
                is InvoicesResult.Success -> {
                    events.notifyProductsChanged()
                    _uiState.update { it.copy(isSaving = false, isDone = true) }
                }
                is InvoicesResult.Failure -> failed(result)
            }
        }
    }

    /** Deletes the product (confirmed by the screen); one invoices name is offered for archiving instead. */
    fun delete() {
        val product = _uiState.value.product ?: return
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            when (val result = repository.delete(product.id)) {
                is InvoicesResult.Success -> {
                    events.notifyProductsChanged()
                    _uiState.update { it.copy(isSaving = false, isDone = true) }
                }
                is InvoicesResult.Failure -> if (result.code == PRODUCT_IN_USE) {
                    _uiState.update { it.copy(isSaving = false, archiveOffer = ArchiveOffer.Product) }
                } else {
                    failed(result)
                }
            }
        }
    }

    fun dismissArchiveOffer() = _uiState.update { it.copy(archiveOffer = null) }

    /** Takes the offer: archives what couldn't be deleted. */
    fun acceptArchiveOffer() {
        when (val offer = _uiState.value.archiveOffer) {
            ArchiveOffer.Product -> setActive(false)
            is ArchiveOffer.Price -> {
                _uiState.update { it.copy(archiveOffer = null) }
                setPriceActive(offer.priceId, active = false)
            }
            null -> Unit
        }
    }

    /** A price change on a saved product: Securo answers the whole product. */
    private fun productCall(offerOnInUse: ArchiveOffer? = null, call: suspend () -> InvoicesResult<Product>) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            when (val result = call()) {
                is InvoicesResult.Success -> {
                    events.notifyProductsChanged()
                    _uiState.update { it.copy(isSaving = false, product = result.value, priceSheet = null) }
                }
                is InvoicesResult.Failure -> if (offerOnInUse != null && result.code == PRICE_IN_USE) {
                    _uiState.update { it.copy(isSaving = false, priceSheet = null, archiveOffer = offerOnInUse) }
                } else {
                    failed(result)
                }
            }
        }
    }

    private fun failed(result: InvoicesResult.Failure) = _uiState.update {
        it.copy(isSaving = false, failure = SaveFailure(result.error, result.code, result.message))
    }

    private companion object {
        const val DEFAULT_CURRENCY = "USD"
        const val PRODUCT_IN_USE = "product_in_use"
        const val PRICE_IN_USE = "price_in_use"
    }
}
