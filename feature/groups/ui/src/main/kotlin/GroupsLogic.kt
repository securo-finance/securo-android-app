package com.usesecuro.feature.groups.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.groups.repositoryapi.BalanceLine
import com.usesecuro.feature.groups.repositoryapi.GroupBalances
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.GroupTransaction
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** The list's tabs, in their order: the default (Active) first. */
internal enum class GroupFilter { ACTIVE, ARCHIVED, ALL }

/** The status tab, then the search: the group's or a member's name, ignoring case and accents. */
internal fun List<SplitGroup>.filteredBy(
    filter: GroupFilter,
    query: String = ""
): List<SplitGroup> {
    val needle = query.normalizedForSearch()
    return filter { group ->
        val status = when (filter) {
            GroupFilter.ACTIVE -> !group.isArchived
            GroupFilter.ARCHIVED -> group.isArchived
            GroupFilter.ALL -> true
        }
        status && (needle.isEmpty() || (listOf(group.name) + group.members.map { it.name }).any {
            it.normalizedForSearch().contains(needle)
        })
    }
}

/**
 * One balance as the viewer reads it: [counterpart] owes you ([owesYou]) or you owe them. For a group
 * shared with you, only your own line with the owner shows ([counterpart] `null`: the owner).
 */
@Immutable
internal data class BalanceRow(
    val counterpart: GroupMember?,
    val line: BalanceLine,
    val owesYou: Boolean
) {
    val amount: Money get() = line.amount.copy(amount = line.amount.amount.abs())
}

internal fun balanceRows(group: SplitGroup, balances: GroupBalances): List<BalanceRow> {
    val members = group.members.associateBy { it.id }
    return if (group.isOwner) {
        // Positive: the member owes the owner (you).
        balances.lines.filter { it.memberId != balances.selfMemberId }
            .map { BalanceRow(members[it.memberId], it, owesYou = it.amount.amount.signum() > 0) }
    } else {
        balances.lines.filter { it.memberId == balances.selfMemberId }
            .map { BalanceRow(null, it, owesYou = it.amount.amount.signum() < 0) }
    }
}

/** What others owe you, and what you owe, in the group's currency (the web's KPI cards). */
internal fun totals(rows: List<BalanceRow>, currency: CurrencyCode): Pair<Money, Money> {
    fun sum(owesYou: Boolean) = rows.filter { it.owesYou == owesYou }
        .fold(BigDecimal.ZERO) { total, row -> total + row.line.amountInDefault.amount.abs() }
    return Money(
        sum(true).setScale(Money.SCALE, RoundingMode.HALF_EVEN),
        currency
    ) to Money(sum(false).setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency)
}

/** The payer and payee a "Settle up" on [row] starts with: whoever owes pays. */
internal fun settleMembers(group: SplitGroup, row: BalanceRow): Pair<String?, String?> {
    val self = group.self?.id
    val other = row.counterpart?.id
    return if (row.owesYou) other to self else self to other
}

@Immutable
internal data class SpendingSummary(
    /** Spending per month, oldest first. */
    val months: List<Pair<LocalDate, BigDecimal>>,
    /** Spending per category id (`null`: uncategorized), largest first. */
    val categories: List<Pair<String?, BigDecimal>>,
    val total: BigDecimal,
)

/**
 * The web's charts: expenses in the group's currency per month (the last [monthCount]) and per
 * category. Other currencies are left out rather than converted.
 */
internal fun spendingSummary(
    transactions: List<GroupTransaction>,
    currency: CurrencyCode,
    today: LocalDate,
    monthCount: Int = 6
): SpendingSummary? {
    val expenses = transactions.filter { !it.isIncome && it.amount.currency == currency }
    if (expenses.isEmpty()) return null
    val firstMonth =
        LocalDate(today.year, today.month, 1).minus(DatePeriod(months = monthCount - 1))
    val months = (0 until monthCount).map { firstMonth.plus(DatePeriod(months = it)) }
        .map { month ->
            month to expenses.filter { it.date.year == month.year && it.date.month == month.month }
                .fold(BigDecimal.ZERO) { sum, t -> sum + t.amount.amount }
        }
    val categories = expenses.groupBy { it.categoryId }
        .map { (id, items) -> id to items.fold(BigDecimal.ZERO) { sum, t -> sum + t.amount.amount } }
        .sortedByDescending { it.second }
    return SpendingSummary(
        months,
        categories,
        expenses.fold(BigDecimal.ZERO) { sum, t -> sum + t.amount.amount })
}
