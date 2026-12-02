package com.usesecuro.feature.assets.ui

import com.usesecuro.core.model.Money
import com.usesecuro.feature.assets.ui.portfolio.UNGROUPED_COLOR
import java.math.BigDecimal
import java.math.MathContext

/** One wallet's part of the total value ([name] `null`: the holdings without a wallet). */
internal data class AllocationLine(val name: String?, val color: String, val amount: Money, val share: Double)

/**
 * How the total value splits across the wallets, largest first, with the holdings without a wallet
 * as what's left: the lines add up to the total. Wallets worth nothing are left out.
 */
internal fun Holdings.allocation(): List<AllocationLine> {
    if (total.amount.signum() <= 0) return emptyList()
    fun share(amount: BigDecimal) = amount.divide(total.amount, MathContext.DECIMAL64).toDouble()
    val wallets = wallets
        .filter { it.total.amount.signum() > 0 }
        .map { AllocationLine(it.group.name, it.group.color, it.total, share(it.total.amount)) }
    val rest = wallets.fold(total.amount) { left, line -> left - line.amount.amount }
    val loose = if (ungrouped.isNotEmpty() && rest.signum() > 0) {
        listOf(AllocationLine(null, UNGROUPED_COLOR, Money(rest, total.currency), share(rest)))
    } else {
        emptyList()
    }
    return (wallets + loose).sortedByDescending { it.amount.amount }
}
