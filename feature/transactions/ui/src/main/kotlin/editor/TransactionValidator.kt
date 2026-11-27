package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.money.parseDecimal
import java.math.BigDecimal

/**
 * Checks the form before saving (a processor of [TransactionEditorViewModel]): the errors to show,
 * and the amount to save when there are none.
 */
internal object TransactionValidator {
    fun validate(state: TransactionEditorUiState): Pair<Set<TransactionFormError>, BigDecimal?> {
        val form = state.form
        val errors = mutableSetOf<TransactionFormError>()
        // Bank-synced rows keep the bank's amount (and its description on older servers).
        val amount = if (state.isRestricted) {
            state.transaction?.amount?.amount
        } else {
            parseAmount(form.amount)?.takeIf { it.signum() > 0 }
                .also { if (it == null) errors += TransactionFormError.INVALID_AMOUNT }
        }
        if (state.canEditDescription && form.description.isBlank()) errors += TransactionFormError.DESCRIPTION_REQUIRED
        if (!state.isRestricted) {
            if (form.accountId == null) errors += TransactionFormError.ACCOUNT_REQUIRED
        }
        if (state.isNew && form.kind == TransactionKind.TRANSFER && (form.toAccountId == null || form.toAccountId == form.accountId)) {
            errors += TransactionFormError.TO_ACCOUNT_INVALID
        }
        // Across currencies each account gets its own amount; one currency needs only the first.
        if (state.editsAmountReceived && state.amountReceived() == null) errors += TransactionFormError.INVALID_AMOUNT_RECEIVED
        if (state.isNew && form.payInInstallments && form.installmentCount() == null) errors += TransactionFormError.INVALID_INSTALLMENTS
        if (state.showsConversion && (form.convertedAmount.parsedOrBlank() == null || (form.fxRate.isNotBlank() && parseDecimal(
                form.fxRate
            ) == null))
        ) {
            errors += TransactionFormError.INVALID_CONVERSION
        }
        if (form.addFee && state.canHaveFee && amount != null) {
            val fee = form.feeSpec()?.amountFor(amount)
            if (fee == null || fee.signum() <= 0) errors += TransactionFormError.INVALID_FEE
        }
        if (form.split && state.canSplit) {
            when (form.splitProblem(amount)) {
                SplitProblem.NO_GROUP -> errors += TransactionFormError.SPLIT_GROUP
                SplitProblem.NO_MEMBERS -> errors += TransactionFormError.SPLIT_MEMBERS
                SplitProblem.AMOUNTS -> errors += TransactionFormError.SPLIT_AMOUNTS
                SplitProblem.PERCENT -> errors += TransactionFormError.SPLIT_PERCENT
                null -> Unit
            }
        }
        if (form.splitCategories && state.canSplitCategories && form.categoryLinesProblem(amount) != null) {
            errors += TransactionFormError.CATEGORY_LINES
        }
        if (form.payback && state.canPayback) {
            when (form.paybackProblem(amount)) {
                PaybackProblem.NO_GROUP -> errors += TransactionFormError.PAYBACK_GROUP
                PaybackProblem.NO_PAYERS -> errors += TransactionFormError.PAYBACK_PAYERS
                PaybackProblem.AMOUNTS -> errors += TransactionFormError.PAYBACK_AMOUNTS
                null -> Unit
            }
        }
        val repeatUntil = form.recurringEndDate
        if (state.isNew && form.canMakeRecurring() && repeatUntil != null && repeatUntil < form.date) {
            errors += TransactionFormError.RECURRING_END_BEFORE_DATE
        }
        return errors to amount
    }
}

/** The amount received the form would save: positive, and only when it can be typed. */
internal fun TransactionEditorUiState.amountReceived(): BigDecimal? =
    parseAmount(form.amountReceived)?.takeIf { editsAmountReceived && it.signum() > 0 }
