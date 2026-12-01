package com.usesecuro.feature.transactions.repositoryapi

import com.usesecuro.core.model.Money
import java.math.BigDecimal

/**
 * Securo 0.23: how a loan payment (a debit on a non-loan account) divides between the principal
 * it repays and the interest, per loan account (`/api/mortgage-payments/{id}`). Empty [parts]: none
 * saved yet.
 */
data class LoanPayment(
    val payment: Money,
    val parts: List<LoanPart>,
)

data class LoanPart(
    val loanAccountId: String,
    val loanName: String,
    val principal: Money,
    val interest: Money,
    /** The bank reports this loan's balance: the principal isn't posted to it again. */
    val bankManaged: Boolean,
    /** Before the loan's recorded balance: saved, but the debt isn't reduced again. */
    val historical: Boolean,
)

/** One loan's part of a payment, as sent: principal and interest add up to the payment over all parts. */
data class LoanPartDraft(val loanAccountId: String, val principal: BigDecimal, val interest: BigDecimal)
