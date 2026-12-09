package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.common.unit.RATIO_SCALE
import com.usesecuro.core.model.Money
import java.math.RoundingMode
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType

/**
 * The net of the selected [rows] as the month's totals count it: income adds, expenses subtract,
 * transfers and ignored rows are left out ([Transaction.countsInTotals]). Each row counts in the
 * primary currency when the server converted it, else in its own. A split expense counts the
 * user's share, as in the month's totals ([selfMemberIds], [Transaction.shareFor]).
 *
 * `null` when nothing selected counts, or when the rows end up in more than one currency (no sum
 * would be honest then).
 */
internal fun selectionNet(rows: Collection<Transaction>, selfMemberIds: Set<String> = emptySet()): Money? {
    val counted = rows.filter { it.countsInTotals }.map { row ->
        val money = row.amountInPrimaryCurrency ?: row.amount
        val full = row.amount.amount
        val share = row.shareFor(selfMemberIds)
        val mine = if (full.signum() == 0 || share.compareTo(full) == 0) money.amount
        else money.amount.multiply(share).divide(full, RATIO_SCALE, RoundingMode.HALF_EVEN).setScale(Money.SCALE, RoundingMode.HALF_EVEN)
        Money(if (row.type == TransactionType.CREDIT) mine else mine.negate(), money.currency)
    }
    if (counted.isEmpty() || counted.distinctBy { it.currency }.size > 1) return null
    return counted.reduce(Money::plus)
}
