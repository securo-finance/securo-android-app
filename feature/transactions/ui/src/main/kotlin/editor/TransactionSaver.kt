package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.CategoryLinesDraft
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.recurring.repositoryapi.RecurringDraft
import com.usesecuro.feature.recurring.repositoryapi.RecurringRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.transactions.repositoryapi.FeeDraft
import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.TransactionDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionPayback
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransferDraft
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Saves the form (a processor of [TransactionEditorViewModel]): a new transaction, transfer or
 * installment series, an edit, the fee that goes with it and, when asked, a recurring rule.
 */
internal class TransactionSaver(
    private val repository: TransactionsRepository,
    private val recurringRepository: RecurringRepository,
) {
    /**
     * [amount] is the validated amount; for a series, [scope] says which installments change.
     * Returns the new transaction's id (a transfer's money-out side), or `null` for an edit.
     */
    suspend fun save(
        state: TransactionEditorUiState,
        amount: BigDecimal,
        scope: SeriesScope,
        feeTexts: FeeTexts?
    ): String? {
        val form = state.form
        val existing = state.transaction
        return when {
            existing == null && form.kind == TransactionKind.TRANSFER -> repository.createTransfer(
                TransferDraft(
                    form.accountId!!,
                    form.toAccountId!!,
                    amount,
                    form.description.trim(),
                    form.date,
                    form.notes.trim().ifEmpty { null },
                    fee = feeDraft(state, feeTexts),
                    destinationAmount = state.amountReceived(),
                ),
            )

            existing == null -> {
                val id = repository.create(
                    form.toDraft(amount, installments = form.installmentCount())
                        .withPayeeName(state).copy(split = state.splitDraft())
                        .copy(categoryLines = state.categoryLinesDraft(amount))
                        .copy(fee = feeDraft(state, feeTexts))
                        .withConversion(state)
                        .copy(billDate = form.billDate.takeIf { state.showsBillDate }),
                )
                if (form.canMakeRecurring()) {
                    // Starts after this transaction, so it is not recorded twice. A clash with an
                    // existing rule leaves the transaction saved and adds no rule.
                    recurringRepository.create(
                        RecurringDraft(
                            description = form.description.trim(),
                            amount = amount,
                            // The transaction's own currency, also when it isn't the account's.
                            currency = state.currency?.let(::CurrencyCode),
                            type = if (form.kind == TransactionKind.INCOME) RecurringType.INCOME else RecurringType.EXPENSE,
                            frequency = form.recurringFrequency,
                            startDate = form.date,
                            endDate = form.recurringEndDate,
                            accountId = form.accountId!!,
                            categoryId = form.categoryId,
                            skipFirst = true,
                        ),
                    )
                }
                id
            }

            else -> {
                repository.update(
                    existing.id,
                    form.toDraft(amount, installments = null).withPayeeName(state)
                        .copy(split = state.splitDraft()).copy(
                            fee = feeDraft(state, feeTexts),
                            removeFee = existing.fee != null && !(form.addFee && state.canHaveFee),
                        ).withConversion(state).copy(
                            billDate = form.billDate.takeIf { state.showsBillDate },
                            changeBillDate = state.changesBillDate,
                            categoryLines = state.categoryLinesDraft(amount),
                            changeCategoryLines = state.changesCategoryLines(amount),
                            reportingDate = form.reportingDate.takeIf { state.showsReportingDate },
                            changeReportingDate = state.changesReportingDate,
                            destinationAmount = state.amountReceived(),
                            payback = state.paybackDraft(amount),
                        ),
                    scope,
                )
                null
            }
        }
    }

    /** The fee to record, with its texts; `null` when the form has none. */
    private fun feeDraft(state: TransactionEditorUiState, texts: FeeTexts?): FeeDraft? {
        val form = state.form
        val spec = form.feeSpec()?.takeIf { form.addFee && state.canHaveFee } ?: return null
        val description =
            form.description.trim().ifEmpty { state.transaction?.description.orEmpty() }
        return FeeDraft(
            // Only while the lock is off: on, the fee always goes to "Taxes & Fees".
            categoryId = form.feeCategoryId.takeIf { !state.lockFeeCategory },
            spec = spec,
            description = texts?.description?.format(description) ?: description,
            notes = texts?.let {
                val percent = "${spec.value.stripTrailingZeros().toPlainString()}%"
                when (spec.mode) {
                    FeeMode.PERCENT -> it.percentNote.format(description, percent)
                    FeeMode.FIXED -> it.fixedNote.format(description)
                    FeeMode.BOTH -> it.bothNote.format(
                        description,
                        percent,
                        spec.fixed?.setScale(Money.SCALE, RoundingMode.HALF_EVEN)?.toPlainString().orEmpty()
                    )
                }
            },
        )
    }
}

/** The currency and, in another currency than the primary one, the conversion the user typed. */
private fun TransactionDraft.withConversion(state: TransactionEditorUiState): TransactionDraft {
    val form = state.form
    if (state.isTransfer || state.isFee) return this
    val converted =
        form.convertedAmount.takeIf { state.showsConversion && it.isNotBlank() }?.let(::parseAmount)
    val rate = form.fxRate.takeIf { state.showsConversion && it.isNotBlank() }?.let(::parseDecimal)
    return copy(
        currency = if (state.isRestricted) null else state.currency,
        amountPrimary = converted,
        fxRate = rate,
        // Back in the primary currency, or both fields blanked: Securo works it out again.
        clearConversion = form.hadConversion && converted == null && rate == null,
    )
}

/** The split to save: the form's when it's on and allowed, else none (which clears one the row had). */
private fun TransactionEditorUiState.splitDraft() =
    if (form.split && canSplit) form.toSplit(splitGroups.firstOrNull { it.id == form.splitGroupId }?.members.orEmpty()) else null

/** The payback to save: the form's when it's on, allowed and adds up, else none (a `null` leaves it alone). */
private fun TransactionEditorUiState.paybackDraft(amount: BigDecimal): TransactionPayback? {
    if (!form.payback || !canPayback || form.paybackProblem(amount) != null) return null
    val self = splitGroups.firstOrNull { it.id == form.paybackGroupId }
        ?.members?.firstOrNull { it.isSelf } ?: return null
    return form.toPayback(self.id)
}

/** The picked payee's name, so the row shows it before the next sync. */
private fun TransactionDraft.withPayeeName(state: TransactionEditorUiState) =
    copy(payeeName = payeeId?.let { id ->
        state.payees.firstOrNull { it.id == id }?.name ?: state.transaction?.payeeName
    })

/** The split across categories to save, when the form has one on. */
private fun TransactionEditorUiState.categoryLinesDraft(amount: BigDecimal): CategoryLinesDraft? =
    form.categoryLinesDraft(amount).takeIf { form.splitCategories && canSplitCategories }

/** Saving changes the split: turned on or off, other parts, or a new amount for a split row. */
private fun TransactionEditorUiState.changesCategoryLines(amount: BigDecimal): Boolean {
    val existing = transaction ?: return false
    if (!canSplitCategories && !form.splitCategories) return false
    val wanted = categoryLinesDraft(amount)
    return (wanted != null) != existing.isSplitByCategory || (wanted != null && !wanted.sameAs(
        existing.categoryLines
    ))
}
