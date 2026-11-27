package com.usesecuro.feature.payees.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeSummary
import com.usesecuro.feature.payees.repositoryapi.PayeeTransaction
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class PayeeDetailUiState(
    val isLoading: Boolean = true,
    /** `null` once loaded means it was deleted or merged away. */
    val payee: Payee? = null,
    /** Online; `null` while loading or offline. */
    val summary: PayeeSummary? = null,
    val recent: List<PayeeTransaction>? = null,
    val onlineFailed: Boolean = false,
    val categories: Map<String, Category> = emptyMap(),
    val primaryCurrency: CurrencyCode = CurrencyCode("USD"),
    val isWorking: Boolean = false,
    val error: PayeesError? = null,
    val errorDetail: String? = null,
    val isDeleted: Boolean = false,
)

@HiltViewModel(assistedFactory = PayeeDetailViewModel.Factory::class)
internal class PayeeDetailViewModel @AssistedInject constructor(
    @Assisted private val payeeId: String,
    private val repository: PayeesRepository,
    categoriesRepository: CategoriesRepository,
    accountsRepository: AccountsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(payeeId: String): PayeeDetailViewModel
    }

    private val status = MutableStateFlow(PayeeDetailUiState())

    val uiState: StateFlow<PayeeDetailUiState> = combine(
        repository.observePayee(payeeId),
        categoriesRepository.observeCategories(),
        accountsRepository.primaryCurrency,
        status,
    ) { payee, categories, primary, status ->
        status.copy(isLoading = false, payee = payee, categories = categories.associateBy { it.id }, primaryCurrency = primary ?: CurrencyCode("USD"))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PayeeDetailUiState())

    init {
        load()
    }

    /** Totals and the latest transactions come from the server. */
    fun load() {
        viewModelScope.launch {
            val summary = repository.summary(payeeId)
            val recent = repository.recentTransactions(payeeId)
            status.update {
                it.copy(
                    summary = (summary as? PayeesResult.Success)?.value ?: it.summary,
                    recent = (recent as? PayeesResult.Success)?.value ?: it.recent,
                    onlineFailed = summary is PayeesResult.Failure,
                )
            }
        }
    }

    fun toggleFavorite() {
        val payee = uiState.value.payee ?: return
        work { repository.setFavorite(payee.id, !payee.isFavorite) }
    }

    fun delete() = work {
        repository.delete(listOf(payeeId)).also { if (it is PayeesResult.Success) status.update { s -> s.copy(isDeleted = true) } }
    }

    private fun work(block: suspend () -> PayeesResult<*>) {
        if (status.value.isWorking) return
        status.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val failure = block() as? PayeesResult.Failure
            status.update { it.copy(isWorking = false, error = failure?.error, errorDetail = failure?.message) }
        }
    }

    fun dismissError() = status.update { it.copy(error = null, errorDetail = null) }
}
