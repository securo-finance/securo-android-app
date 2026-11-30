package com.usesecuro.feature.transactions.ui.loan

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.Money
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.transactions.repositoryapi.LoanPart
import com.usesecuro.feature.transactions.repositoryapi.LoanPartDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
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
import java.math.BigDecimal

/** A loan account the payment can go to, and what was typed for it. */
@Immutable
internal data class LoanRow(val id: String, val name: String, val principal: String = "", val interest: String = "")

@Immutable
internal data class LoanPaymentUiState(
    val isLoading: Boolean = true,
    val loadError: TransactionsError? = null,
    /** The payment being divided. */
    val payment: Money? = null,
    val rows: List<LoanRow> = emptyList(),
    /** The rows as last loaded or saved: what leaving would keep. */
    val savedRows: List<LoanRow> = emptyList(),
    /** What Securo has saved now (empty: no breakdown yet). */
    val saved: List<LoanPart> = emptyList(),
    val isWorking: Boolean = false,
    val message: LoanMessage? = null,
) {
    /** What the typed parts add up to; `null` while one doesn't read as an amount. */
    val partsTotal: BigDecimal?
        get() = rows.flatMap { listOf(it.principal, it.interest) }
            .map { text -> if (text.isBlank()) BigDecimal.ZERO else parseAmount(text)?.takeIf { it.signum() >= 0 } ?: return null }
            .fold(BigDecimal.ZERO, BigDecimal::add)

    /** Something typed that isn't saved yet. */
    val hasChanges: Boolean
        get() = rows != savedRows

    /** The parts add up to the payment, like Securo requires. */
    val canSave: Boolean
        get() = !isWorking && payment != null && partsTotal?.let { it.signum() > 0 && it.compareTo(payment.amount) == 0 } == true
}

internal sealed interface LoanMessage {
    data object Saved : LoanMessage
    data object Removed : LoanMessage
    data class Failed(val error: TransactionsError, val detail: String?) : LoanMessage
}

/**
 * Securo 0.23's loan payment breakdown for one payment (online only, like the web): principal and
 * interest per loan account in the payment's currency; the parts must add up to the payment.
 */
@HiltViewModel(assistedFactory = LoanPaymentViewModel.Factory::class)
internal class LoanPaymentViewModel @AssistedInject constructor(
    @Assisted private val transactionId: String,
    private val repository: TransactionsRepository,
    private val accountsRepository: AccountsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(transactionId: String): LoanPaymentViewModel
    }

    private val _uiState = MutableStateFlow(LoanPaymentUiState())
    val uiState: StateFlow<LoanPaymentUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            when (val result = repository.loanPayment(transactionId)) {
                is TransactionsResult.Failure -> _uiState.update { it.copy(isLoading = false, loadError = result.error) }
                is TransactionsResult.Success -> {
                    val payment = result.value
                    val loans = accountsRepository.observeAccounts().first()
                        .filter { it.type == AccountType.LOAN && it.currency == payment.payment.currency }
                        // A closed loan stays only while this payment still names it.
                        .filter { account -> !account.isClosed || payment.parts.any { it.loanAccountId == account.id } }
                        .sortedBy { it.name.lowercase() }
                    val rows = loans.map { loan ->
                        val part = payment.parts.firstOrNull { it.loanAccountId == loan.id }
                        LoanRow(loan.id, loan.name, part?.principal?.amount?.toPlainString().orEmpty(), part?.interest?.amount?.toPlainString().orEmpty())
                    }
                    _uiState.update { state ->
                        state.copy(isLoading = false, payment = payment.payment, saved = payment.parts, rows = rows, savedRows = rows)
                    }
                }
            }
        }
    }

    fun onPrincipalChange(id: String, text: String) = edit(id) { it.copy(principal = text) }

    fun onInterestChange(id: String, text: String) = edit(id) { it.copy(interest = text) }

    private fun edit(id: String, change: (LoanRow) -> LoanRow) =
        _uiState.update { state -> state.copy(rows = state.rows.map { if (it.id == id) change(it) else it }) }

    fun save() {
        val state = _uiState.value
        if (!state.canSave) return
        // Only the loans the payment goes to: a row left at zero isn't sent.
        val parts = state.rows.mapNotNull { row ->
            val principal = parseAmount(row.principal) ?: BigDecimal.ZERO
            val interest = parseAmount(row.interest) ?: BigDecimal.ZERO
            LoanPartDraft(row.id, principal, interest).takeIf { (principal + interest).signum() > 0 }
        }
        work {
            when (val result = repository.saveLoanPayment(transactionId, parts)) {
                is TransactionsResult.Success -> _uiState.update {
                    it.copy(saved = result.value.parts, savedRows = state.rows, message = LoanMessage.Saved)
                }
                is TransactionsResult.Failure -> failed(result)
            }
        }
    }

    fun remove() = work {
        when (val result = repository.removeLoanPayment(transactionId)) {
            is TransactionsResult.Success -> _uiState.update { state ->
                val cleared = state.rows.map { it.copy(principal = "", interest = "") }
                state.copy(saved = emptyList(), rows = cleared, savedRows = cleared, message = LoanMessage.Removed)
            }

            is TransactionsResult.Failure -> failed(result)
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    private fun failed(result: TransactionsResult.Failure) =
        _uiState.update { it.copy(message = LoanMessage.Failed(result.error, result.message)) }

    private fun work(block: suspend () -> Unit) {
        if (_uiState.value.isWorking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            try {
                block()
            } finally {
                _uiState.update { it.copy(isWorking = false) }
            }
        }
    }
}
