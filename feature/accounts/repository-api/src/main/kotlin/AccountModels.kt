package com.usesecuro.feature.accounts.repositoryapi

import java.math.BigDecimal
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.DateRange
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import kotlinx.datetime.LocalDate

/** Account types offered by Securo (web `ACCOUNT_TYPE_OPTIONS`). */
enum class AccountType(val wireName: String) {
    CHECKING("checking"),
    SAVINGS("savings"),
    CREDIT_CARD("credit_card"),

    /** A loan or financing (Securo 0.16.6; its contract terms, from 0.17, aren't shown yet). */
    LOAN("loan"),
    INVESTMENT("investment"),
    WALLET("wallet"),
    ;

    companion object {
        /** Unknown types fall back to checking, as the web does. */
        fun fromWire(value: String): AccountType =
            entries.firstOrNull { it.wireName == value } ?: CHECKING
    }
}

data class Account(
    val id: String,
    /** What the user sees: their display name, else the account's name. */
    val name: String,
    val type: AccountType,
    val currency: CurrencyCode,
    /**
     * Server-computed balance. For credit cards a positive value is debt, as on the web.
     * For accounts created offline, the opening balance until the server answers.
     */
    val currentBalance: Money,
    /** [currentBalance] in the user's primary currency, when the account uses another one. */
    val balanceInPrimaryCurrency: Money?,
    /** The opening balance the user entered (manual accounts). */
    val openingBalance: Money,
    val institutionName: String?,
    val institutionLogoUrl: String?,
    /** Last 4 characters of the bank's account number, when the provider exposes them. */
    val maskedNumber: String?,
    /** Synced from a bank connection: only display name, type and card details can be edited. */
    val isBankConnected: Boolean,
    val isClosed: Boolean,
    val creditCard: CreditCardDetails?,
    /** Local changes not on the server yet (spec section 6). */
    val syncState: SyncState,
    /** Why the server refused the last local change, when [syncState] is `CONFLICT`. */
    val syncError: String?,
    /** Securo 0.20: money the bank keeps aside in the account, listed but never part of its balance. */
    val reservedBalances: List<ReservedBalance> = emptyList(),
    /** Securo 0.16.6: a card's own open bill on a shared credit line (the line's balance is the whole contract's). */
    val openBill: Money? = null,
    /** A loan's contract terms (Securo 0.17), as far as they are set. */
    val loan: LoanTerms? = null,
    /** The bank connection it syncs from (Securo's `connection_id`), `null` for a manual account. */
    val connectionId: String? = null,
) {
    val isManual: Boolean get() = !isBankConnected
}

data class CreditCardDetails(
    val creditLimit: Money?,
    val availableCredit: Money?,
    val statementCloseDay: Int?,
    val paymentDueDay: Int?,
    val nextCloseDate: LocalDate?,
    val nextDueDate: LocalDate?,
    val minimumPayment: Money?,
    val cardBrand: String?,
)

/** What the user can set. [currency] only applies when creating; Securo cannot change it later. */
data class AccountDraft(
    val name: String,
    val type: AccountType,
    val currency: CurrencyCode,
    /** The balance on the day the account starts being tracked; Securo records it as a transaction. */
    val openingBalance: java.math.BigDecimal,
    val creditLimit: java.math.BigDecimal? = null,
    val statementCloseDay: Int? = null,
    val paymentDueDay: Int? = null,
    val minimumPayment: java.math.BigDecimal? = null,
    val cardBrand: String? = null,
    /** A loan's contract (Securo 0.17); `null` for other types. */
    val loan: LoanTerms? = null,
)

/** Income and expenses for a period (`GET /api/accounts/{id}/summary`). */
data class AccountSummary(
    val range: DateRange,
    val openingBalance: Money,
    val currentBalance: Money,
    val income: Money,
    val expenses: Money,
    val projectedIncome: Money,
    val projectedExpenses: Money,
)

/** A credit card statement (fatura). */
data class CreditCardBill(
    val id: String,
    val dueDate: LocalDate,
    val total: Money,
    val minimumPayment: Money?,
)

enum class AccountsError {
    /** No connection to the server right now; try again later. */
    OFFLINE,
    UNTRUSTED_CERTIFICATE,

    /** The user's workspace role cannot make changes. */
    READ_ONLY,
    NOT_FOUND,

    /** The server refused the change (e.g. already closed, bank-connected). */
    REJECTED,
    SERVER_ERROR,

    /** The server is an older Securo without this (adjusting a loan's balance: Securo 0.17). */
    UNSUPPORTED,
}

sealed interface AccountsResult<out T> {
    data class Success<T>(val value: T) : AccountsResult<T>

    data class Failure(val error: AccountsError, val message: String? = null) :
        AccountsResult<Nothing>
}

/** A reserved balance a bank reports inside an account (Mercado Pago's cofrinhos, caixinhas). */
data class ReservedBalance(val name: String?, val amount: Money)

/** Securo 0.17's loan contract; every term is optional, and the schedule needs them all. Values are Securo's wire names. */
data class LoanTerms(
    val kind: String? = null,
    val originalAmount: BigDecimal? = null,
    /** A percentage (1.5 is 1.5%). */
    val interestRate: BigDecimal? = null,
    val ratePeriod: String? = null,
    val termMonths: Int? = null,
    val firstPaymentDate: LocalDate? = null,
    val amortization: String? = null,
) {
    companion object {
        val KINDS = listOf("mortgage", "auto", "personal", "student", "other")
        val RATE_PERIODS = listOf("monthly", "yearly_effective", "yearly_nominal")
        val AMORTIZATIONS = listOf("price", "sac")
    }
}

/** A loan's schedule, worked out by Securo from its terms (Securo 0.17). */
data class LoanSchedule(
    /** Every term the schedule needs is set; otherwise the rest is empty. */
    val isConfigured: Boolean,
    val currentDebt: Money,
    val monthlyPayment: Money?,
    val remainingPayments: Int?,
    val nextPayment: LoanInstallment?,
    /** Positive when less is owed than the contract expects by now. */
    val aheadBy: Money?,
    val payoffDate: LocalDate?,
    val projectedPayoffDate: LocalDate?,
    val isPaidOff: Boolean,
)

data class LoanInstallment(
    val dueDate: LocalDate,
    val payment: Money,
    val interest: Money,
    val principal: Money
)

/**
 * What the lender's statement says is owed on [date] (not in the future). A debt that grew is
 * recorded as an expense in [categoryId] (optional); one that fell as a payment kept out of income.
 */
data class LoanBalanceInput(
    val balance: BigDecimal,
    val date: LocalDate,
    val description: String,
    val categoryId: String? = null,
)

/** What was recorded: [adjustment] is positive when the debt grew, zero when the app already matched. */
data class LoanBalanceAdjustment(val adjustment: Money, val currentDebt: Money)
