package com.usesecuro.feature.transactions.ui

import com.usesecuro.feature.transactions.repositoryapi.ReimbursementRole
import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption
import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import kotlinx.datetime.LocalDate
import com.usesecuro.core.common.unit.RATIO_SCALE
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer

internal enum class TypeFilter { ALL, INCOME, EXPENSE, TRANSFER }

/** Filters applied on the device to the cached month (the web's filter bar). */
internal data class TransactionFilters(
    val query: String = "",
    val accountId: String? = null,
    /** A category id, or [UNCATEGORIZED]. */
    val categoryId: String? = null,
    val type: TypeFilter = TypeFilter.ALL,
    val pendingOnly: Boolean = false,
    val hideIgnored: Boolean = false,
    val flaggedOnly: Boolean = false,
    val unpaidOnly: Boolean = false,
    val unreadOnly: Boolean = false,
    /** Securo 0.24: rows by their place in a reimbursement link; `null` for all. */
    val reimbursement: ReimbursementFilter? = null,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || accountId != null || categoryId != null || type != TypeFilter.ALL || pendingOnly || hideIgnored || flaggedOnly ||
            unpaidOnly || unreadOnly || reimbursement != null

    /**
     * Only "Unreviewed" is on: an empty result then means the month's triage is done, not that
     * the filters hid something, so the screen says so instead of "No transactions match".
     */
    val isOnlyUnreviewed: Boolean
        get() = unreadOnly && !copy(unreadOnly = false).isActive

    companion object {
        const val UNCATEGORIZED = "__uncategorized__"
    }
}

/** The web's reimbursement filter (`?reimbursement=`): linked either way, one side, or not linked. */
internal enum class ReimbursementFilter(val labelRes: Int) {
    LINKED(R.string.feature_transactions_ui_reimbursement_filter_linked),
    ANCHOR(R.string.feature_transactions_ui_reimbursement_filter_anchor),
    COUNTERPART(R.string.feature_transactions_ui_reimbursement_filter_counterpart),
    UNLINKED(R.string.feature_transactions_ui_reimbursement_filter_unlinked),
}

@Immutable
internal data class FilterOption(val id: String, val name: String)

internal data class TransactionsUiState(
    val month: LocalDate,
    val isCurrentMonth: Boolean = true,
    val currentMonth: LocalDate = month,
    /** The newest month that can be opened (a year ahead, for planned transactions). */
    val lastMonth: LocalDate = month,
    val filters: TransactionFilters = TransactionFilters(),
    val presentation: TransactionsPresentation? = null,
    /** When this month was downloaded; `null` if it is not on the device yet. */
    val fetchedAtEpochMillis: Long? = null,
    val accounts: List<FilterOption> = emptyList(),
    val categories: List<FilterOption> = emptyList(),
    /** A pull-to-refresh is running (the indicator shows). */
    val isRefreshing: Boolean = false,
    /** Any download of the month is running. */
    val isLoading: Boolean = false,
    val error: TransactionsError? = null,
    /** Visible categories for the bulk "Change category" list, grouped like the form's picker. */
    val categoryOptions: List<CategoryOption> = emptyList(),
    /** The groups "Add to group" can split the selection with. */
    val groupOptions: List<SplitGroupOption> = emptyList(),
    val selection: SelectionState = SelectionState(),
)

@Immutable
internal data class DayGroup(val date: LocalDate, val transactions: List<Transaction>)

/** The filtered month, grouped by day, with totals: computed once per change, off the main thread. */
@Immutable
internal data class TransactionsPresentation(
    val days: List<DayGroup>,
    val count: Int,
    /** Everything in the month before filters. */
    val monthCount: Int,
    val income: Money,
    val expense: Money,
    val net: Money,
    /** The rows come from a server that links reimbursements (Securo 0.24): its filter is offered. */
    val reimbursementsSupported: Boolean = false,
    /** The user's member ids across their groups: a split row counts their share ([Transaction.shareFor]). */
    val selfMemberIds: Set<String> = emptySet(),
)

internal fun buildPresentation(
    all: List<Transaction>,
    filters: TransactionFilters,
    primary: CurrencyCode,
    selfMemberIds: Set<String> = emptySet(),
): TransactionsPresentation {
    val collapsed = collapseTransfers(all, filters.accountId)
    val needle = filters.query.normalizedForSearch()
    val visible = collapsed.filter { it.matches(filters, needle) }

    var income = BigDecimal.ZERO
    var expense = BigDecimal.ZERO
    for (transaction in visible) {
        if (!transaction.countsInTotals) continue
        val base = transaction.amountInPrimaryCurrency?.amount
            ?: transaction.amount.amount.takeIf { transaction.amount.currency == primary }
            // No rate for a foreign amount: leave it out rather than add another currency.
            ?: continue
        // A split expense counts your share, not the whole (Securo #1655): scale the primary amount
        // by your part of the original amount.
        val full = transaction.amount.amount
        val share = transaction.shareFor(selfMemberIds)
        val amount = if (full.signum() == 0 || share.compareTo(full) == 0) base
        else base.multiply(share).divide(full, RATIO_SCALE, RoundingMode.HALF_EVEN)
        if (transaction.type == TransactionType.CREDIT) income += amount else expense += amount
    }
    val days = visible.groupBy { it.listDate }.map { (date, rows) -> DayGroup(date, rows) }
    fun money(value: BigDecimal) = Money(value.setScale(Money.SCALE), primary)
    return TransactionsPresentation(
        days = days,
        count = visible.size,
        monthCount = all.size,
        income = money(income),
        expense = money(expense),
        net = money(income - expense),
        reimbursementsSupported = all.any { it.reimbursementsSupported },
        selfMemberIds = selfMemberIds,
    )
}

/**
 * One row per transfer (spec rule 5): the side of the filtered account, else the outgoing side.
 * A side whose counterpart is not in the list stays.
 */
internal fun collapseTransfers(all: List<Transaction>, accountId: String?): List<Transaction> {
    val pairs = all.filter { it.transfer?.pairId != null }.groupBy { it.transfer!!.pairId }
    return all.filter { transaction ->
        val pairId = transaction.transfer?.pairId ?: return@filter true
        val sides = pairs[pairId].orEmpty()
        if (sides.size < 2) return@filter true
        val keep = sides.firstOrNull { accountId != null && it.accountId == accountId }
            ?: sides.firstOrNull { it.type == TransactionType.DEBIT }
            ?: sides.first()
        keep.id == transaction.id
    }
}

private fun Transaction.matches(filters: TransactionFilters, needle: String): Boolean {
    if (filters.accountId != null && accountId != filters.accountId && transfer?.counterpartAccountId != filters.accountId) return false
    when (filters.categoryId) {
        null -> Unit
        // A split has no category of its own, but every part has one (Securo doesn't count it either).
        TransactionFilters.UNCATEGORIZED -> if (categoryId != null || transfer != null || isSplitByCategory) return false
        else -> if (categoryId != filters.categoryId) return false
    }
    when (filters.type) {
        TypeFilter.ALL -> Unit
        TypeFilter.INCOME -> if (transfer != null || type != TransactionType.CREDIT) return false
        TypeFilter.EXPENSE -> if (transfer != null || type != TransactionType.DEBIT) return false
        TypeFilter.TRANSFER -> if (transfer == null) return false
    }
    if (filters.pendingOnly && status != TransactionStatus.PENDING) return false
    if (filters.hideIgnored && isIgnored) return false
    if (filters.flaggedOnly && !isFlagged) return false
    if (filters.unpaidOnly && isPaid) return false
    if (filters.unreadOnly && isRead) return false
    val role = reimbursement?.role
    when (filters.reimbursement) {
        null -> Unit
        ReimbursementFilter.LINKED -> if (role == null) return false
        ReimbursementFilter.ANCHOR -> if (role != ReimbursementRole.ANCHOR) return false
        ReimbursementFilter.COUNTERPART -> if (role != ReimbursementRole.COUNTERPART) return false
        ReimbursementFilter.UNLINKED -> if (role != null) return false
    }
    if (needle.isEmpty()) return true
    return listOfNotNull(description, notes, payeeName, categoryName, accountName, transfer?.counterpartAccountName)
        .any { it.normalizedForSearch().contains(needle) }
}

internal fun String.normalizedForSearch(): String =
    Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
