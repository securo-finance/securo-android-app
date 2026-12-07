package com.usesecuro.feature.groups.ui.settle

import androidx.compose.runtime.mutableStateOf
import com.usesecuro.core.ui.account.AccountKind
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.groups.navigation.SettleUpKey
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsResult
import com.usesecuro.feature.groups.repositoryapi.SettlementDraft
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.groups.ui.R
import com.usesecuro.feature.groups.ui.detail.SettleStart
import com.usesecuro.feature.groups.ui.messageRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SettleUpUiState(
    val isLoading: Boolean = true,
    /** `null` once loaded means the group is gone. */
    val group: SplitGroup? = null,
    /** The group's currency first, then those its balances are in. */
    val currencies: List<String> = emptyList(),
    /** Your open accounts, to record a settlement you pay as a transaction. */
    val accounts: List<AccountOption> = emptyList(),
    /** Transactions on the phone a settlement can be linked to, newest first. */
    val linkable: List<LinkableTransaction> = emptyList(),
    val isSaving: Boolean = false,
    val isDone: Boolean = false,
    val error: GroupsError? = null,
    /** Securo's own words, e.g. why the settlement was refused. */
    val errorDetail: String? = null,
)

/** "Settle up" for one group (online, like the web): records who paid whom, then the detail reloads. */
@HiltViewModel(assistedFactory = SettleUpViewModel.Factory::class)
internal class SettleUpViewModel @AssistedInject constructor(
    @Assisted private val groupId: String,
    private val repository: GroupsRepository,
    accountsRepository: AccountsRepository,
    transactionsRepository: TransactionsRepository,
    private val events: GroupEvents,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(groupId: String): SettleUpViewModel
    }

    private val status = MutableStateFlow(SettleUpUiState())

    val uiState: StateFlow<SettleUpUiState> = combine(
        repository.observeGroup(groupId),
        accountsRepository.observeAccounts(),
        transactionsRepository.observeAll(),
        status,
    ) { group, accounts, transactions, status ->
        status.copy(
            isLoading = false,
            group = group,
            linkable = transactions.toLinkable(),
            currencies = (listOfNotNull(group?.defaultCurrency?.value) + status.currencies).distinct(),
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettleUpUiState())

    init {
        // The balances' currencies, so a settlement can be in any of them (offline, the group's only).
        viewModelScope.launch {
            val balances = repository.balances(groupId) as? GroupsResult.Success
            status.update {
                it.copy(
                    currencies = balances?.value?.lines.orEmpty()
                        .map { line -> line.amount.currency.value })
            }
        }
    }

    fun save(draft: SettlementDraft) {
        if (status.value.isSaving || status.value.isDone) return
        status.update { it.copy(isSaving = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            when (val result = repository.settle(groupId, draft)) {
                is GroupsResult.Success -> {
                    events.notifySettled(groupId)
                    status.update { it.copy(isSaving = false, isDone = true) }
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
}

@Composable
internal fun SettleUpRoute(
    key: SettleUpKey,
    onDone: () -> Unit,
    onBack: () -> Unit,
    viewModel: SettleUpViewModel = hiltViewModel<SettleUpViewModel, SettleUpViewModel.Factory>(
        key = "settle/${key.groupId}",
        creationCallback = { it.create(key.groupId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) onDone() }
    // A group deleted meanwhile: nothing to settle.
    LaunchedEffect(
        uiState.isLoading,
        uiState.group
    ) { if (!uiState.isLoading && uiState.group == null) onBack() }
    SettleUpScreen(
        uiState = uiState,
        start = SettleStart(
            fromMemberId = key.fromMemberId,
            toMemberId = key.toMemberId,
            amount = key.amount?.toBigDecimalOrNull(),
            currency = key.currency ?: uiState.group?.defaultCurrency?.value.orEmpty(),
        ),
        onSave = viewModel::save,
        onBack = onBack,
    )
}

/** "Settle up" as a pushed form: the group's members, amount, date and notes, then Save. */
@Composable
internal fun SettleUpScreen(
    uiState: SettleUpUiState,
    start: SettleStart,
    onSave: (SettlementDraft) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_groups_ui_settle_up),
                onBack = { discard.leave(edited, onBack) }
            )
        },
    ) { padding ->
        val group = uiState.group
        if (uiState.isLoading || group == null) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = dims.layout.formMaxWidth).fillMaxSize()) {
                    val error =
                        uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
                    if (error != null) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
                        ) {
                            Text(
                                error,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(dims.spacing.m),
                            )
                        }
                    }
                    SettleUpForm(
                        group = group,
                        start = start,
                        currencies = uiState.currencies,
                        accounts = uiState.accounts,
                        linkable = uiState.linkable,
                        saving = uiState.isSaving,
                        onSave = onSave,
                        onEditedChange = { edited = it },
                    )
                }
            }
        }
    }
}
