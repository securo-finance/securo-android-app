package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.model.Money
import com.usesecuro.core.common.unit.RATIO_SCALE
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import com.usesecuro.feature.transactions.repositoryapi.FeeSpec
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * A description typed in full that matches a past [transaction]: its account and category come
 * along, so "Mercado" lands where the last "Mercado" did without opening two pickers. Only while
 * the category is still empty, only for the same kind of entry, and only with an account and a
 * category the form still offers. The account only fills an empty one: an account the form already
 * has (picked by hand, or the one it was opened from) stays. Amount and date stay.
 */
internal fun TransactionForm.prefilledFrom(
    transaction: Transaction,
    accounts: List<AccountOption>,
    categories: List<CategoryOption>
): TransactionForm {
    val kindOfPast = if (transaction.type == TransactionType.CREDIT) TransactionKind.INCOME else TransactionKind.EXPENSE
    val category = transaction.categoryId?.takeIf { id -> categories.any { it.id == id } }
    if (categoryId != null || kind == TransactionKind.TRANSFER || transaction.transfer != null || kind != kindOfPast || category == null) {
        return this
    }
    return copy(
        accountId = accountId ?: transaction.accountId.takeIf { id -> accounts.any { it.id == id } },
        categoryId = category,
    )
}

/** Only for plain income or expenses: transfers and installment series repeat on their own terms. */
internal fun TransactionForm.canMakeRecurring(): Boolean =
    makeRecurring && kind != TransactionKind.TRANSFER && !payInInstallments

/** A blank field is fine (`BigDecimal.ZERO` stands for "nothing typed"); `null` means it isn't a number. */
internal fun String.parsedOrBlank(): BigDecimal? =
    if (isBlank()) BigDecimal.ZERO else parseAmount(this)

/** The converted amount changed: the rate follows (converted ÷ amount), like the web. */
internal fun TransactionForm.withConvertedAmount(text: String): TransactionForm {
    val converted = parseAmount(text)
    val amount = parseAmount(amount)?.takeIf { it.signum() != 0 }
    return when {
        converted != null && amount != null -> copy(
            convertedAmount = text,
            fxRate = converted.divide(amount, RATIO_SCALE, RoundingMode.HALF_EVEN)
                .stripTrailingZeros().toPlainString()
        )

        text.isBlank() -> copy(convertedAmount = text, fxRate = "")
        else -> copy(convertedAmount = text)
    }
}

/** The rate changed: the converted amount follows (amount × rate). */
internal fun TransactionForm.withFxRate(text: String): TransactionForm {
    val rate = parseDecimal(text)
    val amount = parseAmount(amount)
    return when {
        rate != null && amount != null -> copy(
            fxRate = text,
            convertedAmount = amount.multiply(rate).setScale(Money.SCALE, RoundingMode.HALF_EVEN)
                .toPlainString()
        )

        text.isBlank() -> copy(fxRate = text, convertedAmount = "")
        else -> copy(fxRate = text)
    }
}

/** The amount changed: with a rate, the converted amount follows. */
internal fun TransactionForm.withAmount(text: String): TransactionForm {
    val rate = parseDecimal(fxRate)
    val amount = parseAmount(text)
    return if (rate != null && amount != null) {
        copy(
            amount = text,
            convertedAmount = amount.multiply(rate).setScale(Money.SCALE, RoundingMode.HALF_EVEN)
                .toPlainString()
        )
    } else {
        copy(amount = text)
    }
}

/**
 * The rate a cross-currency transfer's two amounts imply (received ÷ sent), for the preview under
 * the amount received; `null` until both are positive amounts.
 */
internal fun impliedRate(sent: String, received: String): BigDecimal? {
    val from = parseAmount(sent)?.takeIf { it.signum() > 0 } ?: return null
    val to = parseAmount(received)?.takeIf { it.signum() > 0 } ?: return null
    return to.divide(from, RATIO_SCALE, RoundingMode.HALF_EVEN).stripTrailingZeros()
}

/**
 * The transfer's accounts changed: an amount received typed for another pair of currencies no
 * longer means anything, so it goes (like the web, which clears it on every account change).
 */
internal fun TransactionForm.keepingAmountReceivedFrom(
    previous: TransactionForm,
    accounts: List<AccountOption>
): TransactionForm {
    fun currencyOf(id: String?) = accounts.firstOrNull { it.id == id }?.currency
    val samePair =
        currencyOf(accountId) == currencyOf(previous.accountId) && currencyOf(toAccountId) == currencyOf(
            previous.toAccountId
        )
    return if (samePair || amountReceived != previous.amountReceived) this else copy(amountReceived = "")
}

/** Another currency; back in the primary one, the conversion goes. */
internal fun TransactionForm.withCurrency(code: String, primary: String?): TransactionForm =
    if (code == primary) copy(
        currency = code,
        convertedAmount = "",
        fxRate = ""
    ) else copy(currency = code)

/**
 * A copy of [transaction] to record again: no fee, dated [today]. The amount is the one already
 * typed, if any (a past amount is rarely today's, and typing it again would be the slow part).
 */
internal fun TransactionForm.copiedFrom(
    transaction: Transaction,
    today: LocalDate
): TransactionForm =
    copy(
        kind = when {
            transaction.transfer != null -> TransactionKind.TRANSFER
            transaction.type == TransactionType.CREDIT -> TransactionKind.INCOME
            else -> TransactionKind.EXPENSE
        },
        description = transaction.description,
        accountId = transaction.accountId,
        toAccountId = transaction.transfer?.counterpartAccountId,
        categoryId = transaction.categoryId.takeIf { transaction.transfer == null },
        payeeId = transaction.payeeId.takeIf { transaction.transfer == null },
        date = today,
        isPending = transaction.status == TransactionStatus.PENDING,
        notes = transaction.notes.orEmpty(),
        currency = transaction.amount.currency.value,
        convertedAmount = "",
        fxRate = "",
        amountReceived = "",
        addFee = false,
        payInInstallments = false,
        makeRecurring = false,
        // Dated today, so the copied purchase goes on the card's current bill.
        billDate = null,
    ).withSplitFrom(transaction.split?.takeIf { transaction.transfer == null })
        .copy(splitGroupId = null, splitAmounts = emptyMap())

/**
 * A duplicate of [transaction]: what a suggestion copies ([copiedFrom]) plus the amount (and exact
 * split parts), dated [today]. A transfer opened from the side the money reached still sends from
 * the other account. Across currencies both amounts come along when the other side's is known;
 * otherwise the amount sent stays only when that account has the same currency.
 */
internal fun TransactionForm.duplicatedFrom(
    transaction: Transaction,
    today: LocalDate,
    accounts: List<AccountOption>
): TransactionForm {
    val copied = copiedFrom(transaction, today)
    val incoming = transaction.transfer != null && transaction.type == TransactionType.CREDIT
    val from = if (incoming) transaction.transfer?.counterpartAccountId else copied.accountId
    val other = transaction.transfer?.counterpartAmount
    val sent = when {
        !incoming -> transaction.amount
        other != null -> other
        else -> transaction.amount.takeIf { amount -> accounts.firstOrNull { it.id == from }?.currency == amount.currency.value }
    }
    val to = if (incoming) transaction.accountId else copied.toAccountId
    val toCurrency = accounts.firstOrNull { it.id == to }?.currency
    val received = (if (incoming) transaction.amount else other)
        ?.takeIf { (sent == null || it.currency != sent.currency) && (toCurrency == null || toCurrency == it.currency.value) }
    return copied.copy(
        accountId = from,
        toAccountId = to,
        amount = sent?.amount?.toPlainString().orEmpty(),
        amountReceived = received?.amount?.toPlainString().orEmpty(),
        // The amount is in the account it leaves.
        currency = if (incoming) sent?.currency?.value else copied.currency,
        splitAmounts = if (copied.split) copied.withSplitFrom(transaction.split).splitAmounts else emptyMap(),
    )
}

/** The fee the form describes, or `null` when a fixed amount isn't a positive number. */
internal fun TransactionForm.feeSpec(): FeeSpec? = when (feeMode) {
    FeeMode.PERCENT -> FeeSpec(FeeMode.PERCENT, percentValue(feePercent, feeFine))
    FeeMode.FIXED -> parseAmount(feeFixed)?.takeIf { it.signum() > 0 }
        ?.let { FeeSpec(FeeMode.FIXED, it) }
    // (amount × %) + the fixed amount; the fixed part must be a positive amount too.
    FeeMode.BOTH -> parseAmount(feeFixed)?.takeIf { it.signum() > 0 }
        ?.let { FeeSpec(FeeMode.BOTH, percentValue(feePercent, feeFine), it) }
}

/** The percentage a choice in the sheet stands for: 5 is 5%, or 0.5% with the smaller factor. */
internal fun percentValue(choice: Int, fine: Boolean): BigDecimal {
    val value = BigDecimal(choice.coerceIn(FeeSpec.MIN_PERCENT, FeeSpec.MAX_PERCENT))
    return if (fine) value.movePointLeft(1) else value
}

/** "5%", or with the smaller factor always one decimal ("0.5%", "1.0%"), so the list lines up. */
internal fun percentLabel(choice: Int, fine: Boolean): String {
    val value = percentValue(choice, fine)
    return (if (fine) value.setScale(1).toPlainString() else value.toPlainString()) + "%"
}

internal fun TransactionForm.installmentCount(): Int? =
    if (payInInstallments && kind == TransactionKind.EXPENSE) installments.trim().toIntOrNull()
        ?.takeIf { it in INSTALLMENT_COUNTS } else null

/** With a single group to choose from, it's chosen. */
internal fun TransactionForm.withOnlyGroup(groups: List<SplitGroupOption>): TransactionForm =
    if (split && splitGroupId == null && splitMembers.isEmpty() && groups.size == 1) copy(
        splitGroupId = groups.single().id
    ) else this

/**
 * The due date of the bill a purchase on [date] falls on, as Securo works it out: the cycle closes
 * on the first close day after [date] (a purchase on the close day goes to the next bill), and its
 * bill is due on the first due day after that close. Days past a month's end mean its last day.
 * `null` when the card lacks either day (Securo then keeps the purchase date).
 */
internal fun automaticBillDate(date: LocalDate, cycle: BillingCycle): LocalDate? {
    val closeDay = cycle.closeDay?.takeIf { it > 0 } ?: return null
    val dueDay = cycle.dueDay?.takeIf { it > 0 } ?: return null
    val close = date.dayIn(closeDay)
        .let { if (it > date) it else date.plus(1, DateTimeUnit.MONTH).dayIn(closeDay) }
    return close.dayIn(dueDay)
        .let { if (it > close) it else close.plus(1, DateTimeUnit.MONTH).dayIn(dueDay) }
}

/** [day] of this date's month, or the month's last day when it has fewer. */
private fun LocalDate.dayIn(day: Int): LocalDate {
    val first = LocalDate(year, month, 1)
    val last = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
    return LocalDate(year, month, minOf(day, last.day))
}

internal fun TransactionForm.toDraft(amount: BigDecimal, installments: Int?) = TransactionDraft(
    accountId = accountId!!,
    type = if (kind == TransactionKind.INCOME) TransactionType.CREDIT else TransactionType.DEBIT,
    amount = amount,
    description = description.trim(),
    date = date,
    categoryId = categoryId.takeIf { kind != TransactionKind.TRANSFER },
    notes = notes.trim().ifEmpty { null },
    status = if (isPending) TransactionStatus.PENDING else TransactionStatus.POSTED,
    installments = installments,
    payeeId = payeeId.takeIf { kind != TransactionKind.TRANSFER },
    isIgnored = isIgnored,
    excludeFromReports = excludeFromReports,
    isFlagged = isFlagged,
    flagDueDate = flagDueDate.takeIf { isFlagged },
    flagNote = flagNote.trim().ifEmpty { null }.takeIf { isFlagged },
    isPaid = isPaid,
)

internal fun Transaction.toForm() = TransactionForm(
    kind = when {
        transfer != null -> TransactionKind.TRANSFER
        type == TransactionType.CREDIT -> TransactionKind.INCOME
        else -> TransactionKind.EXPENSE
    },
    amount = amount.amount.toPlainString(),
    description = description,
    accountId = accountId,
    toAccountId = transfer?.counterpartAccountId,
    categoryId = categoryId,
    payeeId = payeeId,
    date = date,
    isPending = status == TransactionStatus.PENDING,
    notes = notes.orEmpty(),
    isIgnored = isIgnored,
    excludeFromReports = excludeFromReports,
    isFlagged = isFlagged,
    flagDueDate = flagDueDate,
    flagNote = flagNote.orEmpty(),
    isPaid = isPaid,
    addFee = fee != null,
    feeMode = fee?.mode ?: FeeMode.PERCENT,
    // A whole percentage reads back as itself; anything smaller (0.5%) as the smaller factor.
    feeFine = fee?.takeIf { it.mode != FeeMode.FIXED }?.value?.let {
        it.stripTrailingZeros().scale() > 0 || it < BigDecimal.ONE
    } == true,
    feePercent = fee?.takeIf { it.mode != FeeMode.FIXED }?.value?.let { value ->
        if (value.stripTrailingZeros()
                .scale() > 0 || value < BigDecimal.ONE
        ) value.movePointRight(1).toInt() else value.toInt()
    } ?: FeeSpec.MIN_PERCENT,
    feeFixed = fee?.let {
        when (it.mode) {
            FeeMode.FIXED -> it.value.toPlainString()
            FeeMode.BOTH -> it.fixed?.toPlainString().orEmpty()
            FeeMode.PERCENT -> ""
        }
    }.orEmpty(),
    currency = amount.currency.value,
    convertedAmount = amountInPrimaryCurrency?.amount?.toPlainString().orEmpty(),
    fxRate = fxRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
    hadConversion = amountInPrimaryCurrency != null || fxRate != null,
    billDate = billDate,
    reportingDate = reportingDate,
    splitCategories = isSplitByCategory,
    categoryLinesByPercent = categoryLines.areByPercent(),
    categoryLines = categoryLines.toLineForms(categoryLines.areByPercent()),
    // A transfer not sent yet: the amount received typed for it (a synced side shows the other one's).
    amountReceived = transfer?.takeIf { it.pairId == null }?.counterpartAmount?.amount?.toPlainString()
        .orEmpty(),
).withSplitFrom(split)

/** Securo accepts 2 to 360 installments (30 years monthly). */
internal val INSTALLMENT_COUNTS = 2..360

/** Digits the installments field takes: up to 360. */
internal const val INSTALLMENT_DIGITS = 3

/**
 * About what [amount] leaving [from] arrives as in [to]'s currency, by the exchange rates the two
 * accounts' balances imply (balance in the primary currency over balance); `null` when either
 * rate is unknown. Only a suggestion: the user confirms or types what actually arrived.
 */
internal fun estimatedAmountReceived(
    amount: BigDecimal,
    from: AccountOption,
    to: AccountOption,
    primary: String?,
): BigDecimal? {
    fun primaryPerUnit(account: AccountOption): BigDecimal? {
        if (account.currency == primary) return BigDecimal.ONE
        val balance = account.balance?.amount ?: return null
        val inPrimary = account.balanceInPrimary?.amount ?: return null
        if (balance.signum() == 0 || inPrimary.signum() == 0) return null
        return inPrimary.divide(balance, MathContext.DECIMAL64)
    }

    val fromRate = primaryPerUnit(from) ?: return null
    val toRate = primaryPerUnit(to) ?: return null
    return amount.multiply(fromRate).divide(toRate, 2, RoundingMode.HALF_EVEN)
        .takeIf { it.signum() > 0 }
}
