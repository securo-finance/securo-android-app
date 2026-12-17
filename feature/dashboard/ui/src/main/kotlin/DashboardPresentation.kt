package com.usesecuro.feature.dashboard.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.Money
import com.usesecuro.feature.dashboard.repositoryapi.CategorySpending
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSnapshot
import com.usesecuro.feature.dashboard.repositoryapi.MonthTotals
import com.usesecuro.feature.dashboard.repositoryapi.UpcomingTransaction
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.common.unit.PERCENT_WHOLE

/**
 * Everything the dashboard draws, computed once per snapshot (not per frame or recomposition).
 * Chart series are primitive arrays so the Canvas code allocates nothing while drawing.
 */
@Immutable
internal data class DashboardPresentation(
    val month: LocalDate,
    /** Accounts plus assets; its currency is the one the dashboard is shown in. */
    val netWorth: Money,
    val income: Money,
    val expenses: Money,
    /** Change from the previous month, as a fraction (0.12 = +12%); `null` when unknown. */
    val incomeChange: Double?,
    val expensesChange: Double?,
    /**
     * Whether the month is still going: its totals so far are set against a whole previous month,
     * so the change is told without calling it good or bad (the web shows last month muted too).
     */
    val monthInProgress: Boolean = false,
    /** Top categories plus "Other" (a `null` name), largest first. */
    val categories: List<CategoryShare>,
    val trend: List<MonthTotals>,
    val upcoming: List<UpcomingTransaction>,
    /** What every recurring row still to come this month adds up to, not only the ones shown. */
    val upcomingTotals: UpcomingTotals? = null,
    val uncategorizedCount: Int,
    val uncategorizedAmount: Money,
    val fetchedAtEpochMillis: Long,
    /** The "Balance evolution" card; `null` while the month has no balance (the card is left out). */
    val balanceFlow: BalanceFlow? = null,
    /** The summary card: money in accounts, assets, and what the month says about saving. */
    val summary: SummaryFigures = SummaryFigures(
        totalBalance = netWorth,
        assetsValue = Money(BigDecimal.ZERO, netWorth.currency),
        cashBalance = Money(BigDecimal.ZERO, netWorth.currency),
        investmentAccounts = Money(BigDecimal.ZERO, netWorth.currency),
    ),
) {
    /**
     * What the spending donut adds up to: its slices, which count pending and projected spending
     * (Securo's `projected_total`), so it can exceed the month's settled [expenses].
     */
    val spendingTotal: Money
        get() = Money(categories.sumOf { it.total.amount }, expenses.currency)
}

/** The summary card's figures, all in the primary currency except [balanceByCurrency]. */
@Immutable
internal data class SummaryFigures(
    /** Money in accounts (Securo's `total_balance_primary`). */
    val totalBalance: Money,
    val assetsValue: Money,
    /** Liquid cash in accounts (Securo 0.21's `cash_balance_primary`). */
    val cashBalance: Money,
    /** Investment-account balances (Securo 0.21's `investment_accounts_primary`); not [assetsValue]. */
    val investmentAccounts: Money,
    /** Each currency's balance in its own currency; empty unless there is more than one. */
    val balanceByCurrency: List<Money> = emptyList(),
    /** Group splits still pending; `null` when they don't reach a cent. */
    val owed: OwedLine? = null,
    val savingsRate: SavingsRate = SavingsRate(percent = 0, tone = Tone.NEUTRAL),
    /** This month's spending carried on at its daily pace to the month's end; `null` otherwise. */
    val projectedSpend: Money? = null,
)

/** "Net X including Y owed to you" or "Net X, you owe Y": [net] is the balance plus what's pending. */
@Immutable
internal data class OwedLine(val net: Money, val pending: Money, val owedToYou: Boolean)

/** Whole percent of income saved; `null` when there is spending but no income (shown as a dash). */
@Immutable
internal data class SavingsRate(val percent: Int?, val tone: Tone)

internal enum class Tone { GOOD, BAD, NEUTRAL }

@Immutable
internal data class CategoryShare(
    /** `null` for the "Other" bucket. */
    val name: String?,
    val color: String?,
    val total: Money,
    /** Fraction of expenses (0–1). */
    val share: Double,
    /** The categories in the slice (several for "Other"; a `null` id is uncategorized spending). */
    val categoryIds: Set<String?> = emptySet(),
) {
    /**
     * Spending with no category. The server names it in its own language ("Sem categoria"), so the
     * phone shows its own word for it instead.
     */
    val isUncategorized: Boolean get() = name != null && categoryIds == setOf(null)

    /** The slice's name: the category's, or the phone's word for "Other" or "Uncategorized". */
    fun label(other: String, uncategorized: String): String = when {
        name == null -> other
        isUncategorized -> uncategorized
        else -> name
    }
}

internal const val MAX_CATEGORIES = 5

/** [today] decides whether the month is the current one, for the spending projection. */
internal fun DashboardSnapshot.toPresentation(today: LocalDate? = null): DashboardPresentation {
    val previousMonth = monthlyTrend.previousOf(month)
    return DashboardPresentation(
        month = month,
        netWorth = summary.netWorth,
        income = summary.income,
        expenses = summary.expenses,
        incomeChange = previousMonth?.let { change(summary.income.amount, it.income.amount) },
        expensesChange = previousMonth?.let { change(summary.expenses.amount, it.expenses.amount) },
        monthInProgress = today != null && isInProgress(month, today),
        categories = spendingByCategory.topWithOther(summary.expenses),
        trend = monthlyTrend,
        upcoming = upcoming.take(MAX_UPCOMING),
        upcomingTotals = upcomingTotals(upcoming),
        uncategorizedCount = summary.uncategorizedCount,
        uncategorizedAmount = summary.uncategorizedAmount,
        fetchedAtEpochMillis = fetchedAtEpochMillis,
        balanceFlow = balanceHistory.toBalanceFlow(),
        summary = SummaryFigures(
            totalBalance = summary.totalBalance,
            assetsValue = summary.assetsValue,
            cashBalance = summary.cashBalance,
            investmentAccounts = summary.investmentAccounts,
            balanceByCurrency = summary.balanceByCurrency.takeIf { it.size > 1 }.orEmpty(),
            owed = owedLine(summary.totalBalance, summary.pendingSharesNet),
            savingsRate = savingsRate(summary.income.amount, summary.expenses.amount),
            projectedSpend = today?.let { projectedSpend(summary.expenses, month, it) },
        ),
    )
}

/**
 * Like the web: `(income − expenses) / income`, in whole percent. Without income, spending is bad
 * news with no rate to show, and nothing at all is a neutral 0%.
 */
internal fun savingsRate(income: BigDecimal, expenses: BigDecimal): SavingsRate = when {
    income.signum() > 0 -> {
        val rate = (income - expenses).multiply(BigDecimal(PERCENT_WHOLE)).divide(income, MathContext.DECIMAL64)
        val tone = when (rate.signum()) {
            1 -> Tone.GOOD
            -1 -> Tone.BAD
            else -> Tone.NEUTRAL
        }
        SavingsRate(rate.setScale(0, RoundingMode.HALF_UP).toInt(), tone)
    }
    expenses.signum() > 0 -> SavingsRate(percent = null, tone = Tone.BAD)
    else -> SavingsRate(percent = 0, tone = Tone.NEUTRAL)
}

/**
 * The month's [expenses] at their daily pace so far, over the whole month: only for the current
 * month ([today]'s) and only once something was spent.
 */
internal fun projectedSpend(expenses: Money, month: LocalDate, today: LocalDate): Money? {
    if (expenses.amount.signum() <= 0 || today.year != month.year || today.month != month.month) return null
    val daysInMonth = today.toJavaLocalDate().lengthOfMonth()
    val amount = expenses.amount
        .multiply(BigDecimal(daysInMonth))
        .divide(BigDecimal(today.day), Money.SCALE, RoundingMode.HALF_EVEN)
    return Money(amount, expenses.currency)
}

/** [today] falls in [month] and isn't its last day, so the month's totals can still grow. */
internal fun isInProgress(month: LocalDate, today: LocalDate): Boolean =
    today.year == month.year && today.month == month.month &&
        today.day < today.toJavaLocalDate().lengthOfMonth()

/** The pending group shares line, once they reach a cent ([pending] positive: owed to the user). */
internal fun owedLine(balance: Money, pending: Money?): OwedLine? {
    if (pending == null || pending.amount.abs() < MIN_PENDING || pending.currency != balance.currency) return null
    return OwedLine(net = balance + pending, pending = Money(pending.amount.abs(), pending.currency), owedToYou = pending.amount.signum() > 0)
}

private val MIN_PENDING = BigDecimal("0.01")

/**
 * The month's fixed commitment: bills and income still to come. A side is `null` when it has no
 * rows (the card shows only the other).
 */
@Immutable
internal data class UpcomingTotals(val bills: Money?, val income: Money?)

/**
 * Sums every row in [upcoming], split into bills and income; `null` when there are none or when
 * they are in more than one currency (an amount the server couldn't convert), so no wrong total
 * is ever shown.
 */
internal fun upcomingTotals(upcoming: List<UpcomingTransaction>): UpcomingTotals? {
    if (upcoming.isEmpty() || upcoming.map { it.amount.currency }.distinct().size > 1) return null
    fun List<UpcomingTransaction>.total(): Money? =
        if (isEmpty()) null else Money(sumOf { it.amount.amount }, first().amount.currency)
    val (income, bills) = upcoming.partition { it.isIncome }
    return UpcomingTotals(bills = bills.total(), income = income.total())
}

/** The next bills only: the rest is one tap away in Recurring. */
private const val MAX_UPCOMING = 3

private fun List<MonthTotals>.previousOf(month: LocalDate): MonthTotals? {
    val index = indexOfFirst { it.month == month }
    return if (index > 0) this[index - 1] else null
}

/** Relative change; `null` when there is nothing to compare against. */
internal fun change(current: BigDecimal, previous: BigDecimal): Double? {
    if (previous.signum() == 0) return null
    return (current - previous).divide(previous.abs(), MathContext.DECIMAL64).toDouble()
}

/** The largest categories, and the rest summed as "Other", so the chart stays readable. */
private fun List<CategorySpending>.topWithOther(expenses: Money): List<CategoryShare> {
    val total = sumOf { it.total.amount }.takeIf { it.signum() > 0 } ?: return emptyList()
    fun share(amount: BigDecimal) = amount.divide(total, MathContext.DECIMAL64).toDouble()
    val top = take(MAX_CATEGORIES).map { CategoryShare(it.name, it.color, it.total, share(it.total.amount), setOf(it.categoryId)) }
    val rest = drop(MAX_CATEGORIES)
    if (rest.isEmpty()) return top
    val restTotal = Money(rest.sumOf { it.total.amount }, expenses.currency)
    return top + CategoryShare(name = null, color = null, total = restTotal, share = share(restTotal.amount), categoryIds = rest.map { it.categoryId }.toSet())
}
