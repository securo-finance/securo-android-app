package com.usesecuro.feature.groups.ui.detail

import com.usesecuro.feature.groups.ui.settle.GroupEvents
import com.usesecuro.core.ui.account.AccountKind
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.groups.repositoryapi.GroupBalances
import com.usesecuro.feature.groups.repositoryapi.GroupTransaction
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsResult
import com.usesecuro.feature.groups.repositoryapi.MemberDraft
import com.usesecuro.feature.groups.repositoryapi.Settlement
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class GroupDetailUiState(
    val isLoading: Boolean = true,
    /** `null` once loaded means it was deleted. */
    val group: SplitGroup? = null,
    /** Online; `null` while loading or offline. */
    val balances: GroupBalances? = null,
    val transactions: List<GroupTransaction>? = null,
    val settlements: List<Settlement>? = null,
    val onlineFailed: Boolean = false,
    val isRefreshing: Boolean = false,
    val categories: Map<String, Category> = emptyMap(),
    /** Yours, to record a settlement you pay. */
    val accounts: List<AccountOption> = emptyList(),
    val isSaving: Boolean = false,
    /** Closes the open dialog or sheet once the server accepted the change. */
    val saved: Int = 0,
    val error: GroupsError? = null,
    val errorDetail: String? = null,
)

@HiltViewModel(assistedFactory = GroupDetailViewModel.Factory::class)
internal class GroupDetailViewModel @AssistedInject constructor(
    @Assisted private val groupId: String,
    private val repository: GroupsRepository,
    categoriesRepository: CategoriesRepository,
    accountsRepository: AccountsRepository,
    events: GroupEvents,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(groupId: String): GroupDetailViewModel
    }

    private val status = MutableStateFlow(GroupDetailUiState())

    val uiState: StateFlow<GroupDetailUiState> = combine(
        repository.observeGroup(groupId),
        categoriesRepository.observeCategories(),
        accountsRepository.observeAccounts(),
        status,
    ) { group, categories, accounts, status ->
        status.copy(
            isLoading = false,
            group = group,
            categories = categories.associateBy { it.id },
            accounts = accounts.filter { !it.isClosed }.sortedBy { it.name.lowercase() }
                .map {
                    AccountOption(
                        it.id,
                        it.name,
                        it.currency.value,
                        it.currentBalance,
                        it.institutionName,
                        kind = AccountKind.fromName(it.type.name),
                        logoUrl = it.institutionLogoUrl,
                    )
                },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupDetailUiState())

    init {
        load()
        // A settlement recorded on its own screen: the balances and the list follow.
        viewModelScope.launch { events.settled.collect { id -> if (id == groupId) load() } }
    }

    /** Balances, transactions and settlements, together (online). */
    fun load(showProgress: Boolean = false) {
        status.update { it.copy(isRefreshing = showProgress) }
        viewModelScope.launch {
            val balances = async { repository.balances(groupId) }
            val transactions = async { repository.transactions(groupId) }
            val settlements = async { repository.settlements(groupId) }
            val b = balances.await()
            val t = transactions.await()
            val s = settlements.await()
            status.update {
                it.copy(
                    isRefreshing = false,
                    balances = (b as? GroupsResult.Success)?.value ?: it.balances,
                    transactions = (t as? GroupsResult.Success)?.value ?: it.transactions,
                    settlements = (s as? GroupsResult.Success)?.value ?: it.settlements,
                    onlineFailed = b is GroupsResult.Failure,
                )
            }
        }
    }

    fun saveMember(memberId: String?, draft: MemberDraft) = save(reload = false) {
        if (memberId == null) repository.addMember(groupId, draft) else repository.updateMember(
            groupId,
            memberId,
            draft
        )
    }

    fun removeMember(memberId: String) = save { repository.removeMember(groupId, memberId) }

    fun deleteSettlement(id: String) = save { repository.deleteSettlement(groupId, id) }

    private fun save(reload: Boolean = true, block: suspend () -> GroupsResult<*>) {
        if (status.value.isSaving) return
        status.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            when (val result = block()) {
                is GroupsResult.Success -> {
                    status.update { it.copy(isSaving = false, saved = it.saved + 1) }
                    if (reload) load()
                }

                is GroupsResult.Failure -> status.update {
                    it.copy(
                        isSaving = false,
                        error = result.error,
                        errorDetail = result.message
                    )
                }
            }
        }
    }

    fun dismissError() = status.update { it.copy(error = null, errorDetail = null) }
}
