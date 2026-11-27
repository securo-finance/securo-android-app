package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.feature.transactions.repositoryapi.PaybackPayer
import com.usesecuro.feature.transactions.repositoryapi.TransactionPayback
import java.math.BigDecimal

/** Why the payback can't be saved yet. */
internal enum class PaybackProblem { NO_GROUP, NO_PAYERS, AMOUNTS }

/** What's wrong with the form's payback for an income of [amount]; `null` when it can be saved. */
internal fun TransactionForm.paybackProblem(amount: BigDecimal?): PaybackProblem? = when {
    paybackGroupId == null -> PaybackProblem.NO_GROUP
    paybackPayers.isEmpty() -> PaybackProblem.NO_PAYERS
    else -> {
        val parts = paybackPayers.map { parseAmount(paybackAmounts[it].orEmpty())?.takeIf { value -> value.signum() > 0 } }
        val total = parts.filterNotNull().fold(BigDecimal.ZERO, BigDecimal::add)
        // Each payer pays a positive amount, and the paybacks can't exceed the money received.
        if (parts.any { it == null } || total.signum() <= 0 || (amount != null && total > amount)) {
            PaybackProblem.AMOUNTS
        } else {
            null
        }
    }
}

/** The payback the form describes, paid to [toMemberId] (the group's "you"); check [paybackProblem] first. */
internal fun TransactionForm.toPayback(toMemberId: String): TransactionPayback = TransactionPayback(
    groupId = paybackGroupId.orEmpty(),
    toMemberId = toMemberId,
    payers = paybackPayers.mapNotNull { id ->
        parseAmount(paybackAmounts[id].orEmpty())?.let { amount -> PaybackPayer(id, amount) }
    },
)
