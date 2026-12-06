package com.usesecuro.feature.accounts.data.mapper

import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.accounts.data.remote.LoanScheduleDto
import com.usesecuro.feature.accounts.repositoryapi.LoanInstallment
import com.usesecuro.feature.accounts.repositoryapi.LoanSchedule
import com.usesecuro.feature.accounts.repositoryapi.LoanTerms
import com.usesecuro.feature.accounts.repositoryapi.ReservedBalance
import com.usesecuro.feature.accounts.data.remote.ReservedBalanceDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.SerializationException
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.DateRange
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.data.local.AccountEntity
import com.usesecuro.feature.accounts.data.remote.AccountCreateDto
import com.usesecuro.feature.accounts.data.remote.AccountDto
import com.usesecuro.feature.accounts.data.remote.AccountSummaryDto
import com.usesecuro.feature.accounts.data.remote.AccountUpdateDto
import com.usesecuro.feature.accounts.data.remote.CreditCardBillDto
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountDraft
import com.usesecuro.feature.accounts.repositoryapi.AccountSummary
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.CreditCardBill
import com.usesecuro.feature.accounts.repositoryapi.CreditCardDetails
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

internal fun AccountDto.toEntity() = AccountEntity(
    id = id,
    name = name,
    displayName = displayName,
    type = type,
    currency = currency,
    balance = balance,
    currentBalance = currentBalance,
    balancePrimary = balancePrimary,
    creditLimit = creditLimit,
    availableCredit = availableCredit,
    statementCloseDay = statementCloseDay,
    paymentDueDay = paymentDueDay,
    nextCloseDate = nextCloseDate,
    nextDueDate = nextDueDate,
    minimumPayment = minimumPayment,
    cardBrand = cardBrand,
    maskedNumber = maskedNumber,
    institutionName = institutionName,
    institutionLogoUrl = institutionLogoUrl,
    connectionId = connectionId,
    isClosed = isClosed,
    syncState = SyncState.SYNCED,
    reservedJson = reservedBalances.takeIf { it.isNotEmpty() }
        ?.let { ReservedCodec.encodeToString(ReservedListSerializer, it) },
    openBillTotal = openBillTotal,
    loanJson = LoanTerms(
        kind = loanKind,
        originalAmount = loanOriginalAmount,
        interestRate = loanInterestRate,
        ratePeriod = loanRatePeriod,
        termMonths = loanTermMonths,
        firstPaymentDate = loanFirstPaymentDate?.take(ISO_DATE_LENGTH)?.let(LocalDate::parse),
        amortization = loanAmortization,
    ).toLoanJson(),
)

private val ReservedCodec = Json { ignoreUnknownKeys = true }
private val ReservedListSerializer = ListSerializer(ReservedBalanceDto.serializer())

/** The stored reserved balances; empty for none or anything unreadable. */
private fun reservedFrom(json: String?): List<ReservedBalance> = json?.let {
    try {
        ReservedCodec.decodeFromString(ReservedListSerializer, it)
            .map { dto -> ReservedBalance(dto.name, dto.amount.money(CurrencyCode(dto.currency))) }
    } catch (_: SerializationException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }
}.orEmpty()

/** A row for an account created on the device, shown right away and pushed on the next sync. */
fun AccountDraft.toNewEntity(): AccountEntity {
    val isCreditCard = type == AccountType.CREDIT_CARD
    return AccountEntity(
        id = AccountEntity.LOCAL_ID_PREFIX + UUID.randomUUID(),
        name = name.trim(),
        displayName = null,
        type = type.wireName,
        currency = currency.value,
        balance = openingBalance,
        currentBalance = openingBalance,
        balancePrimary = null,
        creditLimit = creditLimit.takeIf { isCreditCard },
        availableCredit = null,
        statementCloseDay = statementCloseDay.takeIf { isCreditCard },
        paymentDueDay = paymentDueDay.takeIf { isCreditCard },
        nextCloseDate = null,
        nextDueDate = null,
        minimumPayment = minimumPayment.takeIf { isCreditCard },
        cardBrand = cardBrand?.trim()?.ifEmpty { null }.takeIf { isCreditCard },
        loanJson = loan.takeIf { type == AccountType.LOAN }.toLoanJson(),
        maskedNumber = null,
        institutionName = null,
        institutionLogoUrl = null,
        connectionId = null,
        isClosed = false,
        syncState = SyncState.PENDING_CREATE,
    )
}

/**
 * Applies an edit locally. Bank-connected accounts keep their synced name and balance and take
 * the edit as a display name, as Securo allows.
 */
fun AccountEntity.applyEdit(draft: AccountDraft): AccountEntity {
    val isCreditCard = draft.type == AccountType.CREDIT_CARD
    val connected = connectionId != null
    return copy(
        name = if (connected) name else draft.name.trim(),
        displayName = if (connected) draft.name.trim().takeIf { it != name } else displayName,
        // A type the app doesn't know reads as checking; an edit that keeps it sends back the server's own.
        type = if (AccountType.fromWire(type) == draft.type) type else draft.type.wireName,
        balance = if (connected) balance else draft.openingBalance,
        // The server recomputes the current balance; locally, shift it by the opening change.
        currentBalance = if (connected) currentBalance else currentBalance + (draft.openingBalance - balance),
        creditLimit = draft.creditLimit.takeIf { isCreditCard },
        statementCloseDay = draft.statementCloseDay.takeIf { isCreditCard },
        paymentDueDay = draft.paymentDueDay.takeIf { isCreditCard },
        minimumPayment = draft.minimumPayment.takeIf { isCreditCard },
        cardBrand = draft.cardBrand?.trim()?.ifEmpty { null }.takeIf { isCreditCard },
        loanJson = if (draft.type == AccountType.LOAN) draft.loan.toLoanJson() else null,
        syncState = if (syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE,
        syncError = null,
    )
}

internal fun AccountEntity.toCreateDto() = AccountCreateDto(
    name = name,
    type = type,
    currency = currency,
    balance = balance,
    creditLimit = creditLimit,
    statementCloseDay = statementCloseDay,
    paymentDueDay = paymentDueDay,
    minimumPayment = minimumPayment,
    cardBrand = cardBrand,
    loanKind = loan?.kind,
    loanOriginalAmount = loan?.originalAmount,
    loanInterestRate = loan?.interestRate,
    loanRatePeriod = loan?.ratePeriod,
    loanTermMonths = loan?.termMonths,
    loanFirstPaymentDate = loan?.firstPaymentDate?.toString(),
    loanAmortization = loan?.amortization,
)

internal fun AccountEntity.toUpdateDto(): AccountUpdateDto {
    val connected = connectionId != null
    return AccountUpdateDto(
        name = name.takeUnless { connected },
        displayName = displayName,
        type = type,
        balance = balance.takeUnless { connected },
        creditLimit = creditLimit,
        statementCloseDay = statementCloseDay,
        paymentDueDay = paymentDueDay,
        minimumPayment = minimumPayment,
        cardBrand = cardBrand,
        loanKind = loan?.kind,
        loanOriginalAmount = loan?.originalAmount,
        loanInterestRate = loan?.interestRate,
        loanRatePeriod = loan?.ratePeriod,
        loanTermMonths = loan?.termMonths,
        loanFirstPaymentDate = loan?.firstPaymentDate?.toString(),
        loanAmortization = loan?.amortization,
    )
}

fun AccountEntity.toModel(primaryCurrency: String?): Account {
    val code = CurrencyCode(currency)
    val type = AccountType.fromWire(type)
    return Account(
        id = id,
        name = displayName ?: name,
        type = type,
        currency = code,
        currentBalance = currentBalance.money(code),
        balanceInPrimaryCurrency = balancePrimary
            ?.takeIf { primaryCurrency != null && primaryCurrency != currency }
            ?.money(CurrencyCode(primaryCurrency!!)),
        openingBalance = balance.money(code),
        institutionName = institutionName,
        institutionLogoUrl = institutionLogoUrl,
        maskedNumber = maskedNumber,
        isBankConnected = connectionId != null,
        connectionId = connectionId,
        isClosed = isClosed,
        creditCard = if (type == AccountType.CREDIT_CARD) {
            CreditCardDetails(
                creditLimit = creditLimit?.money(code),
                availableCredit = availableCredit?.money(code),
                statementCloseDay = statementCloseDay,
                paymentDueDay = paymentDueDay,
                nextCloseDate = nextCloseDate?.let(LocalDate::parse),
                nextDueDate = nextDueDate?.let(LocalDate::parse),
                minimumPayment = minimumPayment?.money(code),
                cardBrand = cardBrand,
            )
        } else {
            null
        },
        syncState = syncState,
        syncError = syncError,
        reservedBalances = reservedFrom(reservedJson),
        loan = loanFrom(loanJson),
        openBill = openBillTotal?.money(code),
    )
}

internal fun AccountSummaryDto.toModel(currency: String, range: DateRange): AccountSummary {
    val code = CurrencyCode(currency)
    return AccountSummary(
        range = range,
        openingBalance = openingBalance.money(code),
        currentBalance = currentBalance.money(code),
        income = monthlyIncome.money(code),
        expenses = monthlyExpenses.money(code),
        projectedIncome = projectedIncome.money(code),
        projectedExpenses = projectedExpenses.money(code),
    )
}

internal fun CreditCardBillDto.toModel() = CreditCardBill(
    id = id,
    dueDate = LocalDate.parse(dueDate),
    total = totalAmount.money(CurrencyCode(currency)),
    minimumPayment = minimumPayment?.money(CurrencyCode(currency)),
)

/**
 * Securo sends some values as floats (e.g. converted balances); display them at cent precision.
 * The server remains the source of truth, so nothing rounded here is ever sent back.
 */
private fun BigDecimal.money(currency: CurrencyCode) =
    Money(setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency)

/** The terms as the account row keeps them; `null` when none is set. */
internal fun LoanTerms?.toLoanJson(): String? = this?.takeIf { it != LoanTerms() }?.let {
    ReservedCodec.encodeToString(
        LoanTermsJson.serializer(),
        LoanTermsJson(
            it.kind,
            it.originalAmount,
            it.interestRate,
            it.ratePeriod,
            it.termMonths,
            it.firstPaymentDate?.toString(),
            it.amortization
        ),
    )
}

private fun loanFrom(json: String?): LoanTerms? = json?.let {
    try {
        ReservedCodec.decodeFromString(LoanTermsJson.serializer(), it).let { terms ->
            LoanTerms(
                terms.kind,
                terms.originalAmount,
                terms.interestRate,
                terms.ratePeriod,
                terms.termMonths,
                terms.firstPaymentDate?.let(LocalDate::parse),
                terms.amortization
            )
        }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

@kotlinx.serialization.Serializable
internal data class LoanTermsJson(
    val kind: String? = null,
    @kotlinx.serialization.Serializable(with = BigDecimalSerializer::class) val originalAmount: java.math.BigDecimal? = null,
    @kotlinx.serialization.Serializable(with = BigDecimalSerializer::class) val interestRate: java.math.BigDecimal? = null,
    val ratePeriod: String? = null,
    val termMonths: Int? = null,
    val firstPaymentDate: String? = null,
    val amortization: String? = null,
)

internal fun LoanScheduleDto.toModel(): LoanSchedule {
    val code = CurrencyCode(currency)
    fun BigDecimal.cents() = Money(setScale(Money.SCALE, RoundingMode.HALF_EVEN), code)
    return LoanSchedule(
        isConfigured = configured,
        currentDebt = currentDebt.cents(),
        monthlyPayment = monthlyPayment?.cents(),
        remainingPayments = remainingPayments,
        nextPayment = nextPayment?.let {
            LoanInstallment(
                LocalDate.parse(it.dueDate.take(ISO_DATE_LENGTH)),
                it.payment.cents(),
                it.interest.cents(),
                it.principal.cents()
            )
        },
        aheadBy = aheadBy?.cents(),
        payoffDate = payoffDate?.take(ISO_DATE_LENGTH)?.let(LocalDate::parse),
        projectedPayoffDate = projectedPayoffDate?.take(ISO_DATE_LENGTH)?.let(LocalDate::parse),
        isPaidOff = paidOff,
    )
}

/** The row's loan terms, for the create and update bodies. */
private val AccountEntity.loan: LoanTerms? get() = loanFrom(loanJson)
