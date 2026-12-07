package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType

/**
 * The net of the selected [rows] as the month's totals count it: income adds, expenses subtract,
 * transfers and ignored rows are left out ([Transaction.countsInTotals]). Each row counts in the
 * primary currency when the server converted it, else in its own.
 *
 * `null` when nothing selected counts, or when the rows end up in more than one currency (no sum
 * would be honest then).
 */
internal fun selectionNet(rows: Collection<Transaction>): Money? {
    val counted = rows.filter { it.countsInTotals }.map { row ->
        val money = row.amountInPrimaryCurrency ?: row.amount
        if (row.type == TransactionType.CREDIT) money else Money(money.amount.negate(), money.currency)
    }
    if (counted.isEmpty() || counted.distinctBy { it.currency }.size > 1) return null
    return counted.reduce(Money::plus)
}
