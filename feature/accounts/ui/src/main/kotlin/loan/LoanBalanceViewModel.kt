package com.usesecuro.feature.accounts.ui.loan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceInput
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import java.math.BigDecimal

internal data class LoanBalanceUiState(
    val today: LocalDate,
    val isLoading: Boolean = true,
    val accountName: String = "",
    val currency: String = "",
    /** What the app has the loan owing now (its balance, as a positive debt). */
    val owedNow: Money? = null,
    val balance: String = "",
    val date: LocalDate = today,
    val description: String = "",
    val categoryId: String? = null,
    val categories: List<CategoryOption> = emptyList(),
    val isSaving: Boolean = false,
    val error: AccountsError? = null,
    /** The server's own words when it refuses the statement. */
    val serverMessage: String? = null,
    /** The lender's balance was the app's already: nothing was recorded. */
    val alreadyMatched: Boolean = false,
    val isSaved: Boolean = false,
) {
    val balanceValue: BigDecimal? get() = parseAmount(balance)?.takeIf { it.signum() >= 0 }
    val isFutureDate: Boolean get() = date > today
    val canSave: Boolean get() = !isLoading && !isSaving && balanceValue != null && !isFutureDate
}

internal sealed interface LoanBalanceAction {
    data class BalanceChanged(val text: String) : LoanBalanceAction
    data class DateChanged(val date: LocalDate) : LoanBalanceAction
    data class DescriptionChanged(val text: String) : LoanBalanceAction
    data class CategoryChanged(val id: String) : LoanBalanceAction

    /** [defaultDescription] goes to the server when the description is left blank. */
    data class Save(val defaultDescription: String) : LoanBalanceAction
}

/**
 * Securo 0.20's lender-reported balance: what the lender says is owed on a date. The server turns
 * the gap from the app's balance into one transaction on the loan; when there is none, nothing is
 * recorded and the form says so.
 */
@HiltViewModel(assistedFactory = LoanBalanceViewModel.Factory::class)
internal class LoanBalanceViewModel @AssistedInject constructor(
    @Assisted private val accountId: String,
    private val repository: AccountsRepository,
    private val categoriesRepository: CategoriesRepository,
    clock: DayClock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(accountId: String): LoanBalanceViewModel
    }

    private val _uiState = MutableStateFlow(LoanBalanceUiState(today = clock.today()))
    val uiState: StateFlow<LoanBalanceUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val account = repository.observeAccount(accountId).first()
            val groups = categoriesRepository.observeGroups().first().associate { it.id to it.name }
            val categories = categoriesRepository.observeCategories().first()
                .filter { !it.isHidden }
                .map {
                    CategoryOption(
                        it.id,
                        it.name,
                        it.color,
                        it.groupId?.let(groups::get),
                        it.icon
                    )
                }
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    accountName = account?.name.orEmpty(),
                    currency = account?.currency?.value.orEmpty(),
                    // A loan's balance is negative while something is owed (Securo's own `current_debt`).
                    owedNow = account?.currentBalance?.let {
                        it.copy(
                            amount = it.amount.negate().max(BigDecimal.ZERO)
                        )
                    },
                    categories = categories,
                )
            }
        }
    }

    fun onAction(action: LoanBalanceAction) {
        when (action) {
            is LoanBalanceAction.BalanceChanged -> edit { copy(balance = action.text) }
            is LoanBalanceAction.DateChanged -> edit { copy(date = action.date) }
            is LoanBalanceAction.DescriptionChanged -> edit { copy(description = action.text) }
            is LoanBalanceAction.CategoryChanged -> edit { copy(categoryId = action.id) }
            is LoanBalanceAction.Save -> save(action.defaultDescription)
        }
    }

    /** A change to the form clears what the last save said. */
    private fun edit(change: LoanBalanceUiState.() -> LoanBalanceUiState) {
        _uiState.update {
            it.change().copy(error = null, serverMessage = null, alreadyMatched = false)
        }
    }

    private fun save(defaultDescription: String) {
        val state = _uiState.value
        val balance = state.balanceValue
        if (!state.canSave || balance == null) return
        _uiState.update {
            it.copy(
                isSaving = true,
                error = null,
                serverMessage = null,
                alreadyMatched = false
            )
        }
        viewModelScope.launch {
            val input = LoanBalanceInput(
                balance = balance,
                date = state.date,
                description = state.description.trim().ifEmpty { defaultDescription },
                categoryId = state.categoryId,
            )
            when (val result = repository.adjustLoanBalance(accountId, input)) {
                is AccountsResult.Success -> _uiState.update {
                    if (result.value.adjustment.amount.signum() == 0) {
                        it.copy(isSaving = false, alreadyMatched = true)
                    } else {
                        it.copy(isSaving = false, isSaved = true)
                    }
                }

                is AccountsResult.Failure -> _uiState.update {
                    it.copy(isSaving = false, error = result.error, serverMessage = result.message)
                }
            }
        }
    }
}
