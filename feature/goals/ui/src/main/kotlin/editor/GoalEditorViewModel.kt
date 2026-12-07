package com.usesecuro.feature.goals.ui.editor

import com.usesecuro.feature.goals.repositoryapi.GoalsResult
import com.usesecuro.core.ui.account.AccountKind
import com.usesecuro.core.common.time.DayClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.goals.repositoryapi.Goal
import com.usesecuro.feature.goals.repositoryapi.GoalDraft
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import com.usesecuro.feature.goals.repositoryapi.GoalsRepository
import com.usesecuro.feature.goals.ui.DEFAULT_GOAL_COLOR
import com.usesecuro.feature.goals.ui.DEFAULT_GOAL_ICON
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

/** Text as typed; parsed on save. */
internal data class GoalForm(
    val name: String = "",
    val target: String = "",
    val currency: String = "USD",
    val targetDate: LocalDate? = null,
    val tracking: GoalTracking = GoalTracking.MANUAL,
    /** Manual goals only. */
    val current: String = "",
    /** Account goals only. */
    val accountId: String? = null,
    val assetId: String? = null,
    val assetGroupId: String? = null,
    val icon: String = DEFAULT_GOAL_ICON,
    val color: String = DEFAULT_GOAL_COLOR,
)

internal enum class GoalFormError {
    NAME_REQUIRED,
    INVALID_TARGET,
    INVALID_CURRENT,
    ACCOUNT_REQUIRED,
    ASSET_REQUIRED,
    WALLET_REQUIRED,
}

/** An asset or wallet a goal can follow. */
internal data class LinkOption(val id: String, val name: String)

internal data class GoalEditorUiState(
    val isLoading: Boolean = true,
    /** The user changed something in the form: leaving asks first. */
    val hasChanges: Boolean = false,
    val isNew: Boolean = true,
    val form: GoalForm = GoalForm(),
    val accounts: List<AccountOption> = emptyList(),
    val assets: List<LinkOption> = emptyList(),
    val wallets: List<LinkOption> = emptyList(),
    val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
    val goal: Goal? = null,
    val errors: Set<GoalFormError> = emptySet(),
    val isDone: Boolean = false,
    /** Done by a save (not a delete): Save shows its check before the form closes. */
    val isSaved: Boolean = false,
    /** Securo 0.23's history and projection, for a saved goal. */
    val chart: GoalChartState = GoalChartState.Loading,
) {
    /**
     * Every required field has something in it, so Save can be tapped: the name, the target, and
     * the account, asset or wallet the goal follows. Whether the amounts are valid is still checked
     * on save.
     */
    val hasRequiredFields: Boolean
        get() = form.name.isNotBlank() && form.target.isNotBlank() && when (form.tracking) {
            GoalTracking.ACCOUNT -> form.accountId != null
            GoalTracking.ASSET -> form.assetId != null
            GoalTracking.ASSET_GROUP -> form.assetGroupId != null
            else -> true
        }
}

/** Every tracking Securo offers, in the web's order. */
internal val TrackingChoices: List<GoalTracking> = GoalTracking.entries

@HiltViewModel(assistedFactory = GoalEditorViewModel.Factory::class)
internal class GoalEditorViewModel @AssistedInject constructor(
    @Assisted private val goalId: String?,
    private val repository: GoalsRepository,
    private val accountsRepository: AccountsRepository,
    private val authRepository: AuthRepository,
    private val assetsRepository: AssetsRepository,
    private val dayClock: DayClock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(goalId: String?): GoalEditorViewModel
    }

    private val _uiState = MutableStateFlow(GoalEditorUiState(isNew = goalId == null))
    val uiState: StateFlow<GoalEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val goal = goalId?.let { repository.observe(it).first() }
            val accounts = accountsRepository.observeAccounts().first()
                .filter { !it.isClosed || it.id == goal?.accountId }
                .sortedBy { it.name.lowercase() }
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
                }
            // Archived assets only when the goal already follows one.
            val assets = assetsRepository.observeAssets().first()
                .filter { !it.isArchived || it.id == goal?.assetId }
                .map { LinkOption(it.id, it.name) }
            val wallets =
                assetsRepository.observeGroups().first().map { LinkOption(it.id, it.name) }
            // The server's configured currencies (same list as the web).
            val currencies = authRepository.supportedCurrencies()
            val primary = accountsRepository.primaryCurrency.first()?.value
            val codes = currencies.map { it.code }
            val defaultCurrency =
                listOfNotNull(primary).firstOrNull { it in codes } ?: codes.firstOrNull() ?: "USD"
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    accounts = accounts,
                    assets = assets,
                    wallets = wallets,
                    currencies = currencies,
                    goal = goal,
                    // Like the web: the user's currency by default.
                    form = goal?.toForm() ?: state.form.copy(currency = defaultCurrency),
                )
            }
            goal?.let { loadChart(it) }
        }
    }

    fun retryChart() {
        _uiState.value.goal?.let { goal -> viewModelScope.launch { loadChart(goal) } }
    }

    /** Online; offline (or refused) the forecast still starts from the goal's current amount. */
    private suspend fun loadChart(goal: Goal) {
        _uiState.update { it.copy(chart = GoalChartState.Loading) }
        val today = dayClock.today()
        val chart = when (val result = repository.history(goal, today)) {
            is GoalsResult.Success -> GoalChartState.Loaded(goalChart(goal, result.value.points, today), result.value.note)
            is GoalsResult.Failure -> GoalChartState.Failed(goalChart(goal, emptyList(), today))
        }
        _uiState.update { it.copy(chart = chart) }
    }

    fun onFormChange(form: GoalForm) = _uiState.update {
        it.copy(
            form = form,
            hasChanges = it.hasChanges || form != it.form,
            errors = emptySet()
        )
    }

    fun save() {
        val state = _uiState.value
        if (state.isLoading || state.isDone) return
        val form = state.form
        val errors = mutableSetOf<GoalFormError>()
        if (form.name.isBlank()) errors += GoalFormError.NAME_REQUIRED
        val target = parseAmount(form.target)?.takeIf { it.signum() > 0 }
        if (target == null) errors += GoalFormError.INVALID_TARGET
        val current = if (form.tracking == GoalTracking.MANUAL) {
            if (form.current.isBlank()) java.math.BigDecimal.ZERO else parseAmount(form.current)?.takeIf { it.signum() >= 0 }
        } else {
            java.math.BigDecimal.ZERO
        }
        if (current == null) errors += GoalFormError.INVALID_CURRENT
        if (form.tracking == GoalTracking.ACCOUNT && form.accountId == null) errors += GoalFormError.ACCOUNT_REQUIRED
        if (form.tracking == GoalTracking.ASSET && form.assetId == null) errors += GoalFormError.ASSET_REQUIRED
        if (form.tracking == GoalTracking.ASSET_GROUP && form.assetGroupId == null) errors += GoalFormError.WALLET_REQUIRED
        if (errors.isNotEmpty() || target == null || current == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        val draft = GoalDraft(
            name = form.name.trim(),
            target = target,
            currency = CurrencyCode(form.currency),
            targetDate = form.targetDate,
            tracking = form.tracking,
            currentAmount = current,
            accountId = form.accountId.takeIf { form.tracking == GoalTracking.ACCOUNT },
            assetId = form.assetId.takeIf { form.tracking == GoalTracking.ASSET },
            assetGroupId = form.assetGroupId.takeIf { form.tracking == GoalTracking.ASSET_GROUP },
            icon = form.icon,
            color = form.color,
        )
        viewModelScope.launch {
            if (goalId == null) repository.create(draft) else repository.update(goalId, draft)
            _uiState.update { it.copy(isDone = true, isSaved = true) }
        }
    }

    fun delete() {
        val id = goalId ?: return
        viewModelScope.launch {
            repository.delete(id)
            _uiState.update { it.copy(isDone = true) }
        }
    }
}

private fun Goal.toForm() = GoalForm(
    name = name,
    target = target.amount.stripTrailingZeros().toPlainString(),
    currency = target.currency.value,
    targetDate = targetDate,
    tracking = tracking,
    current = current.amount.stripTrailingZeros().toPlainString(),
    accountId = accountId,
    assetId = assetId,
    assetGroupId = assetGroupId,
    icon = icon ?: DEFAULT_GOAL_ICON,
    color = color ?: DEFAULT_GOAL_COLOR,
)
