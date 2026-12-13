package com.usesecuro.feature.budgets.repositoryapi

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.MathContext

/**
 * A monthly limit for one category (`BudgetRead`). A recurring budget applies from [month] on,
 * until a newer recurring budget of the same category starts; a one-month budget for the same
 * category overrides it for that month only.
 */
data class Budget(
    val id: String,
    val categoryId: String,
    val amount: Money,
    /** First day of the month it applies to (or starts from, when [isRecurring]). */
    val month: LocalDate,
    val isRecurring: Boolean,
    val syncState: SyncState,
    /** Why the server refused the last local change, when [syncState] is `CONFLICT`. */
    val syncError: BudgetSyncError?,
)

enum class BudgetSyncError {
    /** The category already has a budget of this kind for that month. */
    DUPLICATE,

    /** The user's workspace role cannot make changes. */
    READ_ONLY,

    /** Any other refusal. */
    REJECTED,
}

/** How far a budget is through its limit (spec section 6, rule 9). */
enum class BudgetStatus {
    /** Under 80% of the limit. */
    ON_TRACK,

    /** 80% or more: warn. */
    WARNING,

    /** 100% or more: alert. */
    OVER,
}

/**
 * One category in a month: its budget (if any) and what the server says was spent. Amounts are
 * in the user's primary currency, as Securo computes them.
 */
data class BudgetLine(
    val categoryId: String,
    val categoryName: String,
    /** `#RRGGBB`. */
    val categoryColor: String,
    val categoryIcon: String,
    val groupName: String?,
    /** The budget in effect this month; `null` for spending without one. */
    val budget: Budget?,
    /**
     * The month's spending as the web shows it since Securo 0.22: posted, pending and future
     * transactions plus the recurring ones still to come this month.
     */
    val spent: Money,
    /** Posted spending only; what the server's budget notifications count. */
    val settled: Money,
    val previousMonthSpent: Money,
) {
    /** [spent] as a fraction of the limit; `null` without a positive limit. */
    val usedFraction: Double? get() = fractionOf(spent)

    /** [settled] as a fraction of the limit; `null` without a positive limit. */
    val settledFraction: Double? get() = fractionOf(settled)

    /** Limit minus spent; negative when over. */
    val remaining: Money? get() = budget?.let { it.amount - spent }

    val status: BudgetStatus? get() = usedFraction?.let { statusFor(it) }

    private fun fractionOf(value: Money): Double? {
        val limit = budget?.amount?.amount ?: return null
        if (limit.signum() <= 0) return null
        return value.amount.divide(limit, MathContext.DECIMAL64).toDouble()
    }

    companion object {
        const val WARNING_THRESHOLD = 0.8
        const val OVER_THRESHOLD = 1.0

        fun statusFor(fraction: Double): BudgetStatus = when {
            fraction >= OVER_THRESHOLD -> BudgetStatus.OVER
            fraction >= WARNING_THRESHOLD -> BudgetStatus.WARNING
            else -> BudgetStatus.ON_TRACK
        }
    }
}

/** Everything the budgets screen shows for one month. */
data class BudgetMonth(
    val month: LocalDate,
    /** Budgeted categories and categories with spending but no budget. */
    val lines: List<BudgetLine>,
    val currency: CurrencyCode,
    /** When the spending figures were downloaded; `null` if never (budgets still show, at zero). */
    val spendingFetchedAtEpochMillis: Long?,
)

/**
 * The month's budgets added up: what the Budgets screen and the Dashboard show as "spent in
 * budgeted categories". Only categories with a budget count, so spent compares with the limits.
 */
data class BudgetSummary(
    val totalBudget: Money,
    val totalSpent: Money,
    /** Limits minus spent; negative when over. */
    val remaining: Money,
    val usedFraction: Double?,
    val overCount: Int,
    val warningCount: Int,
    val budgetCount: Int,
)

fun BudgetMonth.summary(): BudgetSummary {
    val budgeted = lines.filter { it.budget != null }
    val zero = Money(BigDecimal.ZERO.setScale(Money.SCALE), currency)
    val totalBudget = budgeted.fold(zero) { sum, line -> sum + line.budget!!.amount }
    val totalSpent = budgeted.fold(zero) { sum, line -> sum + line.spent }
    fun fraction(value: Money) =
        if (totalBudget.amount.signum() > 0) value.amount.divide(
            totalBudget.amount,
            MathContext.DECIMAL64
        ).toDouble() else null
    return BudgetSummary(
        totalBudget = totalBudget,
        totalSpent = totalSpent,
        remaining = totalBudget - totalSpent,
        usedFraction = fraction(totalSpent),
        overCount = budgeted.count { it.status == BudgetStatus.OVER },
        warningCount = budgeted.count { it.status == BudgetStatus.WARNING },
        budgetCount = budgeted.size,
    )
}

/** What the user sets when creating a budget. */
data class BudgetDraft(
    val categoryId: String,
    val amount: BigDecimal,
    /** First day of the month. */
    val month: LocalDate,
    val isRecurring: Boolean,
)

/** Which months an amount change affects, for recurring budgets. */
enum class BudgetEditScope {
    /** Change the recurring budget itself: every month it covers, earlier ones included. */
    ALL_MONTHS,

    /** A new recurring amount from the month shown on; earlier months keep the old one. */
    FROM_MONTH,

    /** A one-month override; later months keep the recurring amount. */
    ONLY_MONTH,
}

enum class BudgetsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    READ_ONLY,
    NOT_FOUND,
    REJECTED,
    SERVER_ERROR,

    /** The server is an older Securo without this (budget suggestions, copying a month, the outlook: Securo 0.17). */
    UNSUPPORTED,
}

sealed interface BudgetsResult<out T> {
    data class Success<T>(val value: T) : BudgetsResult<T>

    data class Failure(val error: BudgetsError, val message: String? = null) :
        BudgetsResult<Nothing>
}

/**
 * Bridge to the budgets feature. Offline-first (spec section 6): every budget is cached, so any
 * month can be browsed and changed offline; changes reach the server on the next sync. Spending
 * comes from the server (`/api/budgets/comparison`) and is cached per month.
 */
interface BudgetsRepository {
    fun observeMonth(month: LocalDate): Flow<BudgetMonth>

    fun observeBudget(id: String): Flow<Budget?>

    /** Pushes local changes, pulls every budget, then this [month]'s spending. */
    suspend fun refresh(month: LocalDate): BudgetsResult<Unit>

    /** Returns the new budget's id (a local one until the server assigns its own). */
    suspend fun create(draft: BudgetDraft): String

    /**
     * Changes the amount of budget [id] as seen in [month]. For recurring budgets [scope] picks
     * which months change; one-month budgets always change in place.
     */
    suspend fun updateAmount(
        id: String,
        amount: BigDecimal,
        month: LocalDate,
        scope: BudgetEditScope
    )

    /** Removes the budget; a recurring one stops applying to every month. */
    suspend fun delete(id: String)

    /** Drops a refused local change and takes the server's version again. */
    suspend fun discardLocalChanges(id: String)

    /** Securo 0.19: a limit per spending category from the [months] before [month]; online. */
    suspend fun suggestions(month: LocalDate, months: Int): BudgetsResult<List<BudgetSuggestion>>

    /**
     * Securo 0.17: copies [from]'s budgets into [to], changed by [adjustmentPercent] (10 is 10% more),
     * replacing [to]'s own when [overwrite]; online, then the budgets download again. Returns how many.
     */
    suspend fun copyMonth(
        from: LocalDate,
        to: LocalDate,
        adjustmentPercent: BigDecimal,
        overwrite: Boolean
    ): BudgetsResult<Int>

    /** Securo 0.17: [month]'s end-of-month surplus and the [months] ahead's forecast; online. */
    suspend fun outlook(month: LocalDate, months: Int): BudgetsResult<BudgetOutlook>
}

/** A suggested monthly limit: the average spent in the months Securo looked at. */
data class BudgetSuggestion(
    val categoryId: String,
    val categoryName: String,
    val categoryIcon: String?,
    val categoryColor: String,
    val amount: Money,
    /** The category already has a budget this month. */
    val hasBudget: Boolean,
)

/** The month's surplus (budgeted − projected spending) and how each budget is heading. */
data class BudgetOutlook(
    val month: LocalDate,
    val budgeted: Money,
    val spent: Money,
    val projected: Money,
    val surplus: Money,
    val categories: List<RolloverLine>,
    val forecast: List<ForecastMonth>,
)

data class RolloverLine(
    val categoryName: String,
    val budgeted: Money,
    val projected: Money,
    val remaining: Money
)

data class ForecastMonth(
    val month: LocalDate,
    val budget: Money,
    val spend: Money,
    val variance: Money
)
