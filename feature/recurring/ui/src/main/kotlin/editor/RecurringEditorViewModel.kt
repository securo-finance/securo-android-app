package com.usesecuro.feature.recurring.ui.editor

import com.usesecuro.feature.recurring.repositoryapi.PriceHistory
import com.usesecuro.core.ui.account.AccountKind
import com.usesecuro.core.common.unit.DAYS_OF_MONTH
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringDraft
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringResult
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate

/** Text as typed; parsed on save. */
internal data class RecurringForm(
    val type: RecurringType = RecurringType.EXPENSE,
    val amount: String = "",
    /** ISO code the user picked; `null` follows the account's currency. */
    val currency: String? = null,
    val description: String = "",
    val accountId: String? = null,
    val categoryId: String? = null,
    val frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
    /** Blank follows the start date. */
    val dayOfMonth: String = "",
    val weekendAdjustment: WeekendAdjustment = WeekendAdjustment.NONE,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val autoGenerate: Boolean = true,
    val isActive: Boolean = true,
)

internal enum class RecurringFormError {
    INVALID_AMOUNT,
    DESCRIPTION_REQUIRED,
    ACCOUNT_REQUIRED,
    INVALID_DAY,
    END_BEFORE_START,
    DUPLICATE,
}

internal data class RecurringEditorUiState(
    val isLoading: Boolean = true,
    /** The user changed something in the form: leaving asks first. */
    val hasChanges: Boolean = false,
    val isNew: Boolean = true,
    val form: RecurringForm,
    val accounts: List<AccountOption> = emptyList(),
    val categories: List<CategoryOption> = emptyList(),
    /** What the currency picker offers: the server's currencies. */
    val currencies: List<SupportedCurrency> = emptyList(),
    val rule: RecurringTransaction? = null,
    /** An existing charge's price changes (Securo 0.20), read online; `null` until read or when it can't be. */
    val priceHistory: PriceHistory? = null,
    val errors: Set<RecurringFormError> = emptySet(),
    val isDone: Boolean = false,
    /** Done by a save (not a delete): Save shows its check before the form closes. */
    val isSaved: Boolean = false,
    /** The user's main currency: shown until an account is picked. */
    val primaryCurrency: String? = null,
) {
    /** The rule's currency: the one picked, else the account's, else (no account yet) the main one. */
    val currency: String?
        get() = form.currency ?: accounts.firstOrNull { it.id == form.accountId }?.currency
        ?: primaryCurrency

    /**
     * Every required field has something in it, so Save can be tapped: the amount, the description
     * and the account. Whether the values are valid is still checked on save.
     */
    val hasRequiredFields: Boolean
        get() = !isLoading && form.amount.isNotBlank() && form.description.isNotBlank() && form.accountId != null
}

@HiltViewModel(assistedFactory = RecurringEditorViewModel.Factory::class)
internal class RecurringEditorViewModel @AssistedInject constructor(
    @Assisted private val recurringId: String?,
    private val repository: RecurringRepository,
    private val accountsRepository: AccountsRepository,
    private val categoriesRepository: CategoriesRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(recurringId: String?): RecurringEditorViewModel
    }

    private val _uiState = MutableStateFlow(
        RecurringEditorUiState(
            isNew = recurringId == null,
            form = RecurringForm(startDate = java.time.LocalDate.now().toKotlinLocalDate())
        ),
    )
    val uiState: StateFlow<RecurringEditorUiState> = _uiState.asStateFlow()

    init {
        recurringId?.takeUnless { it.startsWith(RECURRING_LOCAL_PREFIX) }?.let { id ->
            viewModelScope.launch {
                val history = repository.priceHistory(id)
                if (history is RecurringResult.Success) _uiState.update { it.copy(priceHistory = history.value) }
            }
        }
        viewModelScope.launch {
            // Securo's defaults when the server can't be asked, so this works offline.
            val currencies = async { authRepository.supportedCurrencies() }
            val primary = async { accountsRepository.primaryCurrency.first()?.value }
            val rule = recurringId?.let { repository.observe(it).first() }
            val accounts = accountsRepository.observeAccounts().first()
                .filter { !it.isClosed || it.id == rule?.accountId }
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
            val groups = categoriesRepository.observeGroups().first().associate { it.id to it.name }
            val categories = categoriesRepository.observeCategories().first()
                .filter { !it.isHidden || it.id == rule?.categoryId }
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
                    accounts = accounts,
                    categories = categories,
                    currencies = currencies.await(),
                    primaryCurrency = primary.await(),
                    rule = rule,
                    // The only account is picked for you; with several, you choose (the first by name
                    // was often a credit card, saved without noticing).
                    form = rule?.toForm(accounts)
                        ?: state.form.copy(accountId = accounts.singleOrNull()?.id),
                )
            }
        }
    }

    fun onFormChange(form: RecurringForm) =
        _uiState.update {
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
        val errors = mutableSetOf<RecurringFormError>()
        val amount = parseAmount(form.amount)?.takeIf { it.signum() > 0 }
        if (amount == null) errors += RecurringFormError.INVALID_AMOUNT
        if (form.description.isBlank()) errors += RecurringFormError.DESCRIPTION_REQUIRED
        if (form.accountId == null) errors += RecurringFormError.ACCOUNT_REQUIRED
        val day = form.dayOfMonth.trim().takeIf { it.isNotEmpty() && form.frequency.usesDayOfMonth }
        val dayValue = day?.toIntOrNull()
        if (day != null && (dayValue == null || dayValue !in DAYS_OF_MONTH)) errors += RecurringFormError.INVALID_DAY
        if (form.endDate != null && form.endDate < form.startDate) errors += RecurringFormError.END_BEFORE_START
        if (errors.isNotEmpty() || amount == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        val draft = RecurringDraft(
            description = form.description.trim(),
            amount = amount,
            currency = form.currency?.let(::CurrencyCode),
            type = form.type,
            frequency = form.frequency,
            weekendAdjustment = form.weekendAdjustment,
            dayOfMonth = dayValue,
            startDate = form.startDate,
            endDate = form.endDate,
            accountId = form.accountId!!,
            categoryId = form.categoryId,
            autoGenerate = form.autoGenerate,
            isActive = form.isActive,
        )
        viewModelScope.launch {
            val result = if (recurringId == null) repository.create(draft) else repository.update(
                recurringId,
                draft
            )
            if (result is RecurringResult.Failure && result.error == RecurringError.DUPLICATE) {
                _uiState.update { it.copy(errors = setOf(RecurringFormError.DUPLICATE)) }
            } else {
                // Only a save that landed shows the check; any other failure just closes, as before.
                _uiState.update { it.copy(isDone = true, isSaved = result !is RecurringResult.Failure) }
            }
        }
    }

    fun delete() {
        val id = recurringId ?: return
        viewModelScope.launch {
            repository.delete(id)
            _uiState.update { it.copy(isDone = true) }
        }
    }
}

/** The rule's currency stays picked only when it isn't its account's, so a new account brings its own. */
private fun RecurringTransaction.toForm(accounts: List<AccountOption>) = RecurringForm(
    type = type,
    amount = amount.amount.toPlainString(),
    currency = amount.currency.value.takeIf { code -> accounts.firstOrNull { it.id == accountId }?.currency != code },
    description = description,
    accountId = accountId,
    categoryId = categoryId,
    frequency = frequency,
    dayOfMonth = dayOfMonth?.toString().orEmpty(),
    weekendAdjustment = weekendAdjustment,
    startDate = startDate,
    endDate = endDate,
    autoGenerate = autoGenerate,
    isActive = isActive,
)

/** Rules made offline have no server id yet, so Securo has no history for them. */
private const val RECURRING_LOCAL_PREFIX = "local-"
