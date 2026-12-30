package com.usesecuro.feature.dashboard.repositoryapi

import com.usesecuro.core.model.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * One month of the dashboard, as Securo computes it (the `/api/dashboard` endpoints). All amounts are in
 * the user's primary currency. The server is the source of truth; the app only presents.
 */
data class DashboardSnapshot(
    /** First day of the month shown. */
    val month: LocalDate,
    val summary: DashboardSummary,
    /** Largest first. Percentages come from the server and add up to 100. */
    val spendingByCategory: List<CategorySpending>,
    /** Oldest first, ending with [month]. */
    val monthlyTrend: List<MonthTotals>,
    val balanceHistory: BalanceHistory,
    /** Recurring items still due this month, soonest first. */
    val upcoming: List<UpcomingTransaction>,
    /** When this copy was downloaded (epoch millis); older copies are shown while offline. */
    val fetchedAtEpochMillis: Long,
)

data class DashboardSummary(
    /** Money in accounts on [balanceDate]. */
    val totalBalance: Money,
    /** [totalBalance] plus the forecast still due this month. */
    val projectedBalance: Money,
    val assetsValue: Money,
    /** Accounts plus assets, as the web's "Net worth". */
    val netWorth: Money,
    /** Securo 0.21: liquid cash in accounts (checking + savings + wallet), primary currency. */
    val cashBalance: Money,
    /** Securo 0.21: investment-account balances (type=investment), primary currency; not [assetsValue]. */
    val investmentAccounts: Money,
    val income: Money,
    val expenses: Money,
    val projectedIncome: Money,
    val projectedExpenses: Money,
    val balanceDate: LocalDate,
    val accountsCount: Int,
    /** Transactions without a category this month. */
    val uncategorizedCount: Int,
    val uncategorizedAmount: Money,
    /**
     * Money in accounts per currency, each in its own currency (Securo's `total_balance`): the
     * primary currency first, zero balances left out.
     */
    val balanceByCurrency: List<Money> = emptyList(),
    /**
     * What group splits leave pending, in the primary currency (Securo's `pending_shares_net`):
     * positive is owed to the user, negative is what the user owes. `null` when unknown.
     */
    val pendingSharesNet: Money? = null,
)

data class CategorySpending(
    val categoryId: String?,
    val name: String,
    /** `#RRGGBB` from the category, as the web colors it. */
    val color: String,
    val total: Money,
    val percentage: Double,
)

data class MonthTotals(
    val month: LocalDate,
    val income: Money,
    val expenses: Money,
)

/**
 * How the balance moved over the month, compared with past months (the web's "Balance evolution").
 * Every list has one entry per day of the month, index 0 being day 1, and every amount is the
 * change since the month opened, not a balance.
 */
data class BalanceHistory(
    /** `null` for days after today (no balance there yet). */
    val currentChange: List<Money?> = emptyList(),
    /**
     * The balance the month opened with (last month's close); the balance on a day is this plus
     * [currentChange]. `null` in copies saved before the app kept it.
     */
    val openingBalance: Money? = null,
    /** Past months' median and middle 50% per day; empty when compared with a single month. */
    val baseline: List<BaselineDay> = emptyList(),
    /** The one month compared with, when there is only one ([comparisonMonth]); `null` otherwise. */
    val comparison: List<Money?>? = null,
    /** First day of the single month compared with. */
    val comparisonMonth: LocalDate? = null,
)

/**
 * Past months' change since their opening on one day: [median] needs two months with data, the
 * quartiles three (Securo's rule); `null` when there are fewer.
 */
data class BaselineDay(
    val median: Money?,
    val lowerQuartile: Money?,
    val upperQuartile: Money?,
)

data class UpcomingTransaction(
    val description: String,
    val amount: Money,
    val isIncome: Boolean,
    val date: LocalDate,
    val categoryName: String?,
    val categoryColor: String?,
)

enum class DashboardError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
}

/**
 * Bridge to the dashboard feature. Offline-first (spec section 6): [observe] serves the last copy
 * saved on the device; [refresh] downloads a new one.
 */
interface DashboardRepository {
    /** The saved copy of [month] (first day of month), or `null` if there is none yet. */
    fun observe(month: LocalDate): Flow<DashboardSnapshot?>

    /** Downloads [month] from the server and saves it; `null` on success. */
    suspend fun refresh(month: LocalDate): DashboardError?
}
