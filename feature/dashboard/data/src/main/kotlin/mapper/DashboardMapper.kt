package com.usesecuro.feature.dashboard.data.mapper

import com.usesecuro.core.common.unit.PERCENT_WHOLE
import com.usesecuro.core.common.unit.RATIO_SCALE
import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.dashboard.data.remote.CategorySpendingDto
import com.usesecuro.feature.dashboard.data.remote.DailyBalanceDto
import com.usesecuro.feature.dashboard.data.remote.DashboardBundleDto
import com.usesecuro.feature.dashboard.data.remote.SummaryDto
import com.usesecuro.feature.dashboard.repositoryapi.BalanceHistory
import com.usesecuro.feature.dashboard.repositoryapi.CategorySpending
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSnapshot
import com.usesecuro.feature.dashboard.repositoryapi.DashboardSummary
import com.usesecuro.feature.dashboard.repositoryapi.MonthTotals
import com.usesecuro.feature.dashboard.repositoryapi.UpcomingTransaction
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode

fun DashboardBundleDto.toSnapshot(fetchedAtEpochMillis: Long): DashboardSnapshot {
    val currency = CurrencyCode(summary.primaryCurrency)
    fun BigDecimal.money() = Money(setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency)
    return DashboardSnapshot(
        month = LocalDate.parse(month),
        summary = DashboardSummary(
            totalBalance = summary.totalBalancePrimary.money(),
            projectedBalance = summary.projectedBalancePrimary.money(),
            assetsValue = summary.assetsValuePrimary.money(),
            // Securo's total balance already is net worth: accounts (cards and loans subtracted) plus
            // assets (dashboard_service.get_summary adds the assets into it). Adding them again
            // counted every asset twice.
            netWorth = summary.totalBalancePrimary.money(),
            cashBalance = summary.cashBalancePrimary.money(),
            investmentAccounts = summary.investmentAccountsPrimary.money(),
            income = summary.monthlyIncomePrimary.money(),
            // The server reports expenses as a positive amount; keep it so.
            expenses = summary.monthlyExpensesPrimary.abs().money(),
            projectedIncome = summary.projectedIncomePrimary.money(),
            projectedExpenses = summary.projectedExpensesPrimary.abs().money(),
            balanceDate = LocalDate.parse(summary.balanceDate),
            accountsCount = summary.accountsCount,
            uncategorizedCount = summary.pendingCategorization,
            uncategorizedAmount = summary.pendingCategorizationAmount.abs().money(),
            balanceByCurrency = summary.balanceByCurrency(currency),
            pendingSharesNet = summary.pendingSharesNet.money(),
        ),
        spendingByCategory = spending.toCategorySpending { it.money() },
        monthlyTrend = trend.map {
            MonthTotals(
                LocalDate.parse("${it.month}-01"),
                it.income.money(),
                it.expenses.abs().money()
            )
        },
        balanceHistory = BalanceHistory(
            currentMonth = balanceHistory.current.toDaily { it?.money() },
            previousMonth = balanceHistory.previous.toDaily { it?.money() },
        ),
        upcoming = upcoming
            .map {
                UpcomingTransaction(
                    description = it.description,
                    // Converted amount when the recurring item uses another currency.
                    amount = it.amountPrimary?.abs()?.money() ?: Money(
                        it.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                        CurrencyCode(it.currency)
                    ),
                    isIncome = it.type == TRANSACTION_TYPE_CREDIT,
                    date = LocalDate.parse(it.date),
                    categoryName = it.categoryName,
                    categoryColor = it.categoryColor,
                )
            }
            .sortedBy { it.date },
        fetchedAtEpochMillis = fetchedAtEpochMillis,
        layout = layout?.map { it.id },
    )
}

/**
 * What each category took this month, largest first, as the web's spending ring shows it: the
 * all-in amount (settled plus pending and future transactions and recurring projections), falling
 * back to the settled total on servers that don't send it. Categories with nothing spent are left
 * out, and each share is of the amounts shown, so the shares add up to 100%.
 */
private fun List<CategorySpendingDto>.toCategorySpending(money: (BigDecimal) -> Money): List<CategorySpending> {
    val rows = map { it to (it.projectedTotal ?: it.total) }
        .filter { (_, amount) -> amount.signum() > 0 }
        .sortedByDescending { (_, amount) -> amount }
    val sum = rows.fold(BigDecimal.ZERO) { acc, (_, amount) -> acc + amount }
    return rows.map { (row, amount) ->
        CategorySpending(
            categoryId = row.categoryId,
            name = row.categoryName,
            color = row.categoryColor,
            total = money(amount),
            percentage = amount.divide(sum, RATIO_SCALE, RoundingMode.HALF_EVEN)
                .multiply(BigDecimal(PERCENT_WHOLE))
                .toDouble(),
        )
    }
}

/** Orders by day so index 0 is day 1, whatever order the server used. */
private fun List<DailyBalanceDto>.toDaily(map: (BigDecimal?) -> Money?): List<Money?> {
    val byDay = associateBy { it.day }
    val days = maxOfOrNull { it.day } ?: return emptyList()
    return (1..days).map { day -> map(byDay[day]?.balance) }
}

/**
 * Securo's `total_balance`, one amount per currency in that currency: the primary currency first,
 * then the others by code. Zero balances and codes that aren't ISO 4217 are left out.
 */
private fun SummaryDto.balanceByCurrency(primary: CurrencyCode): List<Money> =
    totalBalance.mapNotNull { (code, amount) ->
        val currency = runCatching { CurrencyCode(code) }.getOrNull() ?: return@mapNotNull null
        Money(
            amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            currency
        ).takeIf { amount.signum() != 0 }
    }.sortedWith(compareBy<Money> { it.currency != primary }.thenBy { it.currency.value })
