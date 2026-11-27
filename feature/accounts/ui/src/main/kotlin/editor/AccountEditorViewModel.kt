package com.usesecuro.feature.accounts.ui.editor

import kotlinx.datetime.LocalDate
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.feature.accounts.repositoryapi.LoanTerms
import com.usesecuro.core.common.unit.DAYS_OF_MONTH
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.account.AccountRules
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountDraft
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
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

/** Text as typed; parsed on save so the user can type freely (e.g. "1.234,56" or "-50"). */
internal data class AccountForm(
    val name: String = "",
    val type: AccountType = AccountType.CHECKING,
    val currency: String = "",
    val openingBalance: String = "0",
    val creditLimit: String = "",
    val statementCloseDay: String = "",
    val paymentDueDay: String = "",
    val minimumPayment: String = "",
    val cardBrand: String = "",
    /** Securo 0.17's loan contract, as typed (wire names for the choices). */
    val loanKind: String? = null,
    val loanAmount: String = "",
    val loanRate: String = "",
    val loanRatePeriod: String = LoanTerms.RATE_PERIODS[1],
    val loanTermMonths: String = "",
    val loanFirstPayment: LocalDate? = null,
    val loanAmortization: String = LoanTerms.AMORTIZATIONS.first(),
)

internal enum class AccountFormError {
    /** A loan term that isn't a number, or not above zero. */
    INVALID_LOAN,
    NAME_REQUIRED,
    INVALID_BALANCE,
    INVALID_CREDIT_LIMIT,
    INVALID_CLOSE_DAY,
    INVALID_DUE_DAY,
    INVALID_MINIMUM_PAYMENT,
    INVALID_CURRENCY,
}

internal data class AccountEditorUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    /** Bank-connected: the name becomes a display name; balance and currency come from the bank. */
    val isBankConnected: Boolean = false,
    val form: AccountForm = AccountForm(),
    val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
    val errors: Set<AccountFormError> = emptySet(),
    val isSaved: Boolean = false,
)

@HiltViewModel(assistedFactory = AccountEditorViewModel.Factory::class)
internal class AccountEditorViewModel @AssistedInject constructor(
    @Assisted private val accountId: String?,
    private val repository: AccountsRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(accountId: String?): AccountEditorViewModel
    }

    private val _uiState = MutableStateFlow(AccountEditorUiState(isNew = accountId == null))
    val uiState: StateFlow<AccountEditorUiState> = _uiState.asStateFlow()

    /** The id the saved account ended up with (a local id for new ones). */
    var savedAccountId: String? = accountId
        private set

    init {
        viewModelScope.launch {
            // The server's configured currencies (same list as the web's register/setup pages).
            val currencies = authRepository.supportedCurrencies()
            val existing = accountId?.let { repository.observeAccount(it).first() }
            val primary = repository.primaryCurrency.first()?.value
            _uiState.update {
                it.copy(
                    isLoading = false,
                    currencies = currencies,
                    isBankConnected = existing?.isBankConnected == true,
                    form = existing?.toForm() ?: AccountForm(
                        currency = defaultCurrency(
                            primary,
                            currencies
                        )
                    ),
                )
            }
        }
    }

    fun onFormChange(form: AccountForm) =
        _uiState.update { it.copy(form = form, errors = emptySet()) }

    fun save() {
        val state = _uiState.value
        if (state.isLoading || state.isSaved) return
        val (draft, errors) = state.form.toDraft(state.currencies, requireCurrency = state.isNew)
        if (draft == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        viewModelScope.launch {
            savedAccountId = if (accountId == null) repository.create(draft) else accountId.also {
                repository.update(
                    it,
                    draft
                )
            }
            _uiState.update { it.copy(isSaved = true) }
        }
    }

    /** The primary currency when the server offers it, then the device's, then the server's first. */
    private fun defaultCurrency(primary: String?, currencies: List<SupportedCurrency>): String {
        val codes = currencies.map { it.code }
        return listOfNotNull(primary, AccountRules.defaultCurrency()).firstOrNull { it in codes }
            ?: codes.firstOrNull() ?: "USD"
    }
}

private fun Account.toForm() = AccountForm(
    name = name,
    type = type,
    currency = currency.value,
    openingBalance = openingBalance.amount.toPlainString(),
    creditLimit = creditCard?.creditLimit?.amount?.toPlainString().orEmpty(),
    statementCloseDay = creditCard?.statementCloseDay?.toString().orEmpty(),
    paymentDueDay = creditCard?.paymentDueDay?.toString().orEmpty(),
    minimumPayment = creditCard?.minimumPayment?.amount?.toPlainString().orEmpty(),
    cardBrand = creditCard?.cardBrand.orEmpty(),
    loanKind = loan?.kind,
    loanAmount = loan?.originalAmount?.stripTrailingZeros()?.toPlainString().orEmpty(),
    loanRate = loan?.interestRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
    loanRatePeriod = loan?.ratePeriod ?: LoanTerms.RATE_PERIODS[1],
    loanTermMonths = loan?.termMonths?.toString().orEmpty(),
    loanFirstPayment = loan?.firstPaymentDate,
    loanAmortization = loan?.amortization ?: LoanTerms.AMORTIZATIONS.first(),
)

/** Parses and validates the form; returns the draft, or the errors to show. */
internal fun AccountForm.toDraft(
    currencies: List<SupportedCurrency>,
    requireCurrency: Boolean,
): Pair<AccountDraft?, Set<AccountFormError>> {
    val errors = mutableSetOf<AccountFormError>()
    val isCard = type == AccountType.CREDIT_CARD
    if (name.isBlank()) errors += AccountFormError.NAME_REQUIRED
    val balance =
        parseAmount(openingBalance).also { if (it == null) errors += AccountFormError.INVALID_BALANCE }
    if (requireCurrency && currencies.none { it.code == currency }) errors += AccountFormError.INVALID_CURRENCY

    val limit = optionalAmount(creditLimit, isCard, AccountFormError.INVALID_CREDIT_LIMIT, errors)
    val minimum =
        optionalAmount(minimumPayment, isCard, AccountFormError.INVALID_MINIMUM_PAYMENT, errors)
    val closeDay =
        optionalDay(statementCloseDay, isCard, AccountFormError.INVALID_CLOSE_DAY, errors)
    val dueDay = optionalDay(paymentDueDay, isCard, AccountFormError.INVALID_DUE_DAY, errors)

    val loan = if (type == AccountType.LOAN) loanTerms(errors) else null
    if (errors.isNotEmpty() || balance == null) return null to errors
    return AccountDraft(
        name = name.trim(),
        type = type,
        currency = CurrencyCode(currency.ifBlank { "USD" }),
        openingBalance = balance,
        creditLimit = limit.takeIf { isCard },
        statementCloseDay = closeDay.takeIf { isCard },
        paymentDueDay = dueDay.takeIf { isCard },
        minimumPayment = minimum.takeIf { isCard },
        cardBrand = cardBrand.trim().ifEmpty { null }.takeIf { isCard },
        loan = loan,
    ) to emptySet()
}

/** The loan terms typed; a blank one stays unset, a wrong one is an error. */
private fun AccountForm.loanTerms(errors: MutableSet<AccountFormError>): LoanTerms {
    fun positive(text: String): BigDecimal? =
        if (text.isBlank()) null else parseDecimal(text)?.takeIf { it.signum() > 0 }
            .also { if (it == null) errors += AccountFormError.INVALID_LOAN }

    val rate = if (loanRate.isBlank()) null else parseDecimal(loanRate)?.takeIf { it.signum() >= 0 }
        .also { if (it == null) errors += AccountFormError.INVALID_LOAN }
    val term = if (loanTermMonths.isBlank()) null else loanTermMonths.toIntOrNull()
        ?.takeIf { it in 1..MAX_LOAN_MONTHS }
        .also { if (it == null) errors += AccountFormError.INVALID_LOAN }
    return LoanTerms(
        loanKind,
        positive(loanAmount),
        rate,
        loanRatePeriod,
        term,
        loanFirstPayment,
        loanAmortization
    )
}

/** Securo takes terms up to 50 years. */
private const val MAX_LOAN_MONTHS = 600

private fun optionalAmount(
    text: String,
    relevant: Boolean,
    error: AccountFormError,
    errors: MutableSet<AccountFormError>,
): BigDecimal? {
    if (!relevant || text.isBlank()) return null
    return parseAmount(text)?.takeIf { it.signum() >= 0 } ?: null.also { errors += error }
}

private fun optionalDay(
    text: String,
    relevant: Boolean,
    error: AccountFormError,
    errors: MutableSet<AccountFormError>,
): Int? {
    if (!relevant || text.isBlank()) return null
    return text.trim().toIntOrNull()?.takeIf { it in DAYS_OF_MONTH }
        ?: null.also { errors += error }
}
