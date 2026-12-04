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
 * How the account balance changed since last month, from the daily balance history: today's balance
 * against last month's last day. The server often sends only the current month, so the baseline
 * falls back to the start of this month (its day-1 balance is roughly last month's close). `null`
 * when there's nothing to compare against, the baseline was zero, or the fallback would compare
 * today's balance with itself (only one day known yet, which would always read "+0%").
 */
private fun accountsChange(history: BalanceHistory): Double? {
    val nowIndex = history.currentMonth.indexOfLast { it != null }
    val now = history.currentMonth.getOrNull(nowIndex)?.amount ?: return null
    val firstIndex = history.currentMonth.indexOfFirst { it != null }
    val baseline = history.previousMonth.lastOrNull { it != null }?.amount
        ?: history.currentMonth[firstIndex]?.amount?.takeIf { firstIndex < nowIndex }
    if (baseline == null || baseline.signum() == 0) return null
    return (now - baseline).divide(baseline.abs(), MathContext.DECIMAL64).toDouble()
}
