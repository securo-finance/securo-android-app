package com.usesecuro.feature.accounts.ui.detail

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.LoanSchedule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.DateRange
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountSummary
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.accounts.repositoryapi.CreditCardBill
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
import kotlinx.datetime.toKotlinLocalDate
import java.time.LocalDate
import java.time.YearMonth

/** Server data that is fetched live (not cached): it needs the server's transaction math. */
internal sealed interface Remote<out T> {
    data object Loading : Remote<Nothing>
    data class Loaded<T>(val value: T) : Remote<T>
    data class Failed(val error: AccountsError) : Remote<Nothing>
}

internal data class AccountDetailUiState(
    val isLoading: Boolean = true,
    /** `null` once loaded means the account no longer exists (deleted, or removed on the server). */
    val account: Account? = null,
    /** This month's income and expenses. */
    val summary: Remote<AccountSummary> = Remote.Loading,
    val bills: Remote<List<CreditCardBill>> = Remote.Loaded(emptyList()),
    /** A loan's schedule (Securo 0.17), read online; `null` for other accounts. */
    val loanSchedule: LoanSchedule? = null,
    /** The newest transactions of this account on the device, newest first. */
    val latestTransactions: List<Transaction> = emptyList(),
    val isWorking: Boolean = false,
    val message: AccountsError? = null,
    /** The account was deleted from this screen; leave it. */
    val isDeleted: Boolean = false,
)

internal sealed interface AccountDetailAction {
    data object Close : AccountDetailAction
    data object Reopen : AccountDetailAction
    data object Delete : AccountDetailAction
    data object DiscardLocalChanges : AccountDetailAction
    data object RetryServerData : AccountDetailAction
    data object MessageShown : AccountDetailAction
}

@HiltViewModel(assistedFactory = AccountDetailViewModel.Factory::class)
internal class AccountDetailViewModel @AssistedInject constructor(
    @Assisted private val accountId: String,
    private val repository: AccountsRepository,
    transactions: TransactionsRepository? = null,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(accountId: String): AccountDetailViewModel
    }

    /** Injectable for tests. */
    internal var today: () -> LocalDate = LocalDate::now

    private val extra = MutableStateFlow(Extra())

    /** The account's latest transactions saved on the device (its own side of a transfer). */
    private val latest = transactions?.observeAll()?.map { all ->
        all.filter { it.accountId == accountId }
            .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.id })
            .take(LATEST_TRANSACTIONS)
    } ?: flowOf(emptyList())

    val uiState: StateFlow<AccountDetailUiState> =
        combine(repository.observeAccount(accountId), extra, latest) { account, extra, latest ->
            AccountDetailUiState(
                latestTransactions = latest,
                isLoading = false,
                account = account,
                summary = extra.summary,
                bills = extra.bills,
                loanSchedule = extra.loanSchedule.takeIf { account?.type == AccountType.LOAN },
                isWorking = extra.isWorking,
                message = extra.message,
                isDeleted = extra.isDeleted,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountDetailUiState())

    init {
        loadServerData()
    }

    fun onAction(action: AccountDetailAction) {
        when (action) {
            AccountDetailAction.Close -> serverAction { repository.close(accountId) }
            AccountDetailAction.Reopen -> serverAction { repository.reopen(accountId) }
            AccountDetailAction.Delete -> viewModelScope.launch {
                repository.delete(accountId)
                extra.update { it.copy(isDeleted = true) }
            }

            AccountDetailAction.DiscardLocalChanges -> viewModelScope.launch {
                repository.discardLocalChanges(
                    accountId
                )
            }

            AccountDetailAction.RetryServerData -> loadServerData()
            AccountDetailAction.MessageShown -> extra.update { it.copy(message = null) }
        }
    }

    private fun loadServerData() {
        val month = YearMonth.from(today())
        val range =
            DateRange(month.atDay(1).toKotlinLocalDate(), month.atEndOfMonth().toKotlinLocalDate())
        extra.update { it.copy(summary = Remote.Loading) }
        viewModelScope.launch {
            val summary = repository.summary(accountId, range).toRemote()
            extra.update { it.copy(summary = summary) }
        }
        // Only credit cards have bills; the screen shows them only for those.
        extra.update { it.copy(bills = Remote.Loading) }
        viewModelScope.launch {
            val bills = repository.bills(accountId).toRemote()
            extra.update { it.copy(bills = bills) }
        }
        // A loan's schedule; other accounts answer 404 and show nothing.
        viewModelScope.launch {
            val schedule = (repository.loanSchedule(accountId) as? AccountsResult.Success)?.value
            extra.update { it.copy(loanSchedule = schedule) }
        }
    }

    private fun serverAction(call: suspend () -> AccountsResult<Unit>) {
        if (extra.value.isWorking) return
        extra.update { it.copy(isWorking = true, message = null) }
        viewModelScope.launch {
            val failure = call() as? AccountsResult.Failure
            extra.update { it.copy(isWorking = false, message = failure?.error) }
            if (failure == null) loadServerData()
        }
    }

    private fun <T> AccountsResult<T>.toRemote(): Remote<T> = when (this) {
        is AccountsResult.Success -> Remote.Loaded(value)
        is AccountsResult.Failure -> Remote.Failed(error)
    }

    private data class Extra(
        val summary: Remote<AccountSummary> = Remote.Loading,
        val bills: Remote<List<CreditCardBill>> = Remote.Loaded(emptyList()),
        val loanSchedule: LoanSchedule? = null,
        val isWorking: Boolean = false,
        val message: AccountsError? = null,
        val isDeleted: Boolean = false,
    )
}

/** How many transactions the account's detail lists. */
private const val LATEST_TRANSACTIONS = 5
