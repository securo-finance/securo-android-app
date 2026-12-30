package com.usesecuro.feature.accounts.ui.list

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.Money
import com.usesecuro.feature.dashboard.repositoryapi.BalanceHistory
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSnapshot
import java.math.MathContext

/**
 * The card at the top of the accounts list: net worth and what it is made of, as Securo computed
 * it for the current month (the dashboard copy saved on the device).
 */
@Immutable
internal data class NetWorthFigures(
    val netWorth: Money,
    val inAccounts: Money,
    val inAssets: Money,
    /** [inAccounts] plus what is still due this month. */
    val endOfMonth: Money,
    /** Account balance change from the end of last month (0.05 = +5%); `null` when unknown. */
    val vsLastMonth: Double? = null,
)

/** The card's figures; `null` until the current month's dashboard has been downloaded once. */
internal fun netWorthOf(snapshot: DashboardSnapshot?): NetWorthFigures? = snapshot?.let {
    val summary = it.summary
    // Securo's total (and its projection) already include the assets: what's in accounts is the
    // rest, so the card's parts add up to its net worth.
    NetWorthFigures(
        netWorth = summary.netWorth,
        inAccounts = summary.totalBalance - summary.assetsValue,
        inAssets = summary.assetsValue,
        endOfMonth = summary.projectedBalance - summary.assetsValue,
        vsLastMonth = accountsChange(it.balanceHistory),
    )
}

/**
 * How the account balance changed since last month: today's balance against the month's opening
 * balance (last month's close), both from Securo's balance history. `null` when there's no balance
 * yet or the opening balance is zero (or unknown, as in copies saved by older versions).
 */
private fun accountsChange(history: BalanceHistory): Double? {
    val change = history.currentChange.lastOrNull { it != null }?.amount ?: return null
    val opening = history.openingBalance?.amount?.takeIf { it.signum() != 0 } ?: return null
    return change.divide(opening.abs(), MathContext.DECIMAL64).toDouble()
}
