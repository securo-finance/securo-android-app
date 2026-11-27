package com.usesecuro.feature.invoices.ui.products

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
internal data class ProductsUiState(
    /** Archived products instead of the active ones. */
    val archived: Boolean = false,
    val query: String = "",
    /** `null` until the first answer. */
    val products: List<Product>? = null,
    val isRefreshing: Boolean = false,
    val error: InvoicesError? = null,
    val message: InvoicesError? = null,
)

/** The catalog, read from Securo each time: active or archived products, searched by name. */
@HiltViewModel
internal class ProductsViewModel @Inject constructor(
    private val repository: ProductsRepository,
    events: InvoiceEvents,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProductsUiState())
    val uiState: StateFlow<ProductsUiState> = _uiState.asStateFlow()
    private var job: Job? = null

    init {
        refresh()
        viewModelScope.launch { events.productsChanged.collect { refresh() } }
    }

    /** Reads the list again (a running read is replaced); [showProgress] for pull-to-refresh. */
    fun refresh(showProgress: Boolean = false, debounce: Boolean = false) {
        job?.cancel()
        _uiState.update { it.copy(isRefreshing = showProgress) }
        val state = _uiState.value
        job = viewModelScope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MILLIS)
            val result = repository.list(active = !state.archived, query = state.query)
            _uiState.update { current ->
                when (result) {
                    is InvoicesResult.Success -> current.copy(products = result.value.sortedBy { it.name.lowercase() }, isRefreshing = false, error = null)
                    is InvoicesResult.Failure -> if (current.products == null || result.error == InvoicesError.NOT_AVAILABLE) {
                        current.copy(error = result.error, isRefreshing = false)
                    } else {
                        current.copy(message = result.error, isRefreshing = false)
                    }
                }
            }
        }
    }

    fun showArchived(archived: Boolean) {
        if (archived == _uiState.value.archived) return
        _uiState.update { it.copy(archived = archived, products = null, error = null) }
        refresh()
    }

    fun search(query: String) {
        _uiState.update { it.copy(query = query) }
        refresh(debounce = true)
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    private companion object {
        /** Typing pauses this long before Securo is asked. */
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}
