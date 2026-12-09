package com.usesecuro.feature.recurring.repositoryapi

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** How often a recurring transaction happens (Securo's `frequency`). */
enum class RecurringFrequency(val wireName: String, private val perYear: Int) {
    WEEKLY("weekly", 52),
    BIWEEKLY("biweekly", 26),
    MONTHLY("monthly", 12),
    QUARTERLY("quarterly", 4),
    SEMIANNUAL("semiannual", 2),
    YEARLY("yearly", 1),
    ;

    /** Occurrences per month on average, for "about X per month" totals. */
    val perMonth: BigDecimal
        get() = BigDecimal(perYear).divide(
            BigDecimal(12),
            10,
            java.math.RoundingMode.HALF_EVEN
        )

    /** Monthly-based schedules can pin a day of the month; weekly ones follow the start date. */
    val usesDayOfMonth: Boolean get() = this != WEEKLY && this != BIWEEKLY

    companion object {
        /** Securo treats unknown values as monthly. */
        fun fromWire(value: String): RecurringFrequency =
            entries.firstOrNull { it.wireName == value } ?: MONTHLY
    }
}

/** What happens when an occurrence falls on a weekend (only the transaction date moves). */
enum class WeekendAdjustment(val wireName: String) {
    NONE("none"),
    PREVIOUS_FRIDAY("previous_friday"),
    NEXT_MONDAY("next_monday"),
    ;

    companion object {
        fun fromWire(value: String?): WeekendAdjustment =
            entries.firstOrNull { it.wireName == value } ?: NONE
    }
}

enum class RecurringType(val wireName: String) {
    EXPENSE("debit"),
    INCOME("credit"),
    ;

    companion object {
        fun fromWire(value: String): RecurringType =
            if (value == INCOME.wireName) INCOME else EXPENSE
    }
}

/**
 * A recurring bill or income (`RecurringTransactionRead`). Securo computes [nextOccurrence] and
 * generates the transactions (spec section 1: no server jobs on the device).
 */
data class RecurringTransaction(
    val id: String,
    val description: String,
    /** Positive; [type] gives the direction. */
    val amount: Money,
    /** [amount] in the primary currency (at the start date's rate), when the currencies differ. */
    val amountInPrimaryCurrency: Money?,
    val type: RecurringType,
    val frequency: RecurringFrequency,
    val weekendAdjustment: WeekendAdjustment,
    /** Pinned day for monthly-based schedules; `null` follows the start date. */
    val dayOfMonth: Int?,
    val startDate: LocalDate,
    /** Inclusive; the server deactivates the rule after it. */
    val endDate: LocalDate?,
    val accountId: String?,
    val accountName: String?,
    val categoryId: String?,
    val categoryName: String?,
    /** `#RRGGBB`. */
    val categoryColor: String?,
    /** The category's lucide icon name. */
    val categoryIcon: String? = null,
    /**
     * The next due date, as the server last computed it. For local changes not synced yet it may be
     * out of date (new rules show their start date).
     */
    val nextOccurrence: LocalDate?,
    /** Paused, or past its end date. */
    val isActive: Boolean,
    /** Securo creates each transaction when due; otherwise it waits for the real (bank) charge. */
    val autoGenerate: Boolean,
    val syncState: SyncState,
    val syncError: String?,
) {
    /** About how much this adds per month, in the primary currency; `null` without a known rate. */
    fun monthlyEquivalent(primary: Money?): Money? {
        val base = primary ?: return null
        return base.copy(
            amount = (base.amount * frequency.perMonth).setScale(
                2,
                java.math.RoundingMode.HALF_EVEN
            )
        )
    }
}

/** What the user sets when creating or editing a recurring transaction. */
data class RecurringDraft(
    val description: String,
    /** Positive. */
    val amount: BigDecimal,
    /** The currency of [amount] and of each generated transaction; `null` is the account's. */
    val currency: CurrencyCode? = null,
    val type: RecurringType,
    val frequency: RecurringFrequency,
    val weekendAdjustment: WeekendAdjustment = WeekendAdjustment.NONE,
    val dayOfMonth: Int? = null,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val accountId: String,
    val categoryId: String? = null,
    val autoGenerate: Boolean = true,
    /** Edit only (new rules start active). */
    val isActive: Boolean = true,
    /** Create only: the start date is already a transaction (e.g. "Make recurring"); begin with the next one. */
    val skipFirst: Boolean = false,
)

enum class RecurringError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    READ_ONLY,
    NOT_FOUND,
    REJECTED,
    SERVER_ERROR,

    /** Another rule already has this description, frequency and start date (Securo's unique key). */
    DUPLICATE,
}

sealed interface RecurringResult<out T> {
    data class Success<T>(val value: T) : RecurringResult<T>

    data class Failure(val error: RecurringError, val message: String? = null) :
        RecurringResult<Nothing>
}

/**
 * Bridge to the recurring feature. Offline-first: every rule is cached; creating, editing and
 * deleting work offline and reach the server on the next sync. Generating transactions is the
 * server's job ([generateNow] asks it to run now).
 */
interface RecurringRepository {
    /** Every rule, active ones first by next occurrence. */
    fun observeAll(): Flow<List<RecurringTransaction>>

    fun observe(id: String): Flow<RecurringTransaction?>

    /** Pushes local changes, then pulls every rule and this month's [RecurringMonthSummary]. */
    suspend fun refresh(): RecurringResult<Unit>

    /**
     * Securo's summary of [month] (its first day) as last downloaded; `null` before the first
     * download, or from a server too old to compute it.
     */
    fun observeMonthSummary(month: LocalDate): Flow<RecurringMonthSummary?>

    /** Returns the new rule's id, or [RecurringError.DUPLICATE] (nothing is queued then). */
    suspend fun create(draft: RecurringDraft): RecurringResult<String>

    suspend fun update(id: String, draft: RecurringDraft): RecurringResult<Unit>

    /** Transactions already created keep existing but lose their link. */
    suspend fun delete(id: String)

    suspend fun discardLocalChanges(id: String)

    /** Asks Securo to create every transaction due up to today; returns how many it created. */
    suspend fun generateNow(): RecurringResult<Int>

    /** How the charge's amount changed over its transactions (Securo 0.20), worked out by the server each time. */
    suspend fun priceHistory(id: String): RecurringResult<PriceHistory>

    /** Each charge's latest price change in the last 30 days, newest first, worked out by the server. */
    suspend fun recentPriceChanges(): RecurringResult<List<RecentPriceChange>>
}

/** A charge's latest price change, from Securo's list of recent ones. */
data class RecentPriceChange(val recurringId: String, val change: PriceChange)

/**
 * What the active rules expect in one month, worked out by Securo (`RecurringMonthSummary`): each
 * occurrence in the month counts once, converted at the month's rate; transfers are left out.
 */
data class RecurringMonthSummary(
    /** The month's first day. */
    val month: LocalDate,
    val income: Money,
    val expenses: Money,
    val net: Money,
    /** Occurrences of transfer-like categories, kept out of the totals. */
    val transferCount: Int,
    /** Occurrences left out because Securo had no exchange rate for them. */
    val unconvertedCount: Int,
)

/** Whether Securo could compare the charge's transactions yet. */
enum class PriceHistoryStatus { NOT_ENOUGH_CHARGES, NO_CHANGE, CHANGED }

/** One change of the charge's amount between two of its transactions. */
data class PriceChange(
    val previousDate: LocalDate,
    val currentDate: LocalDate,
    val previous: Money,
    val current: Money,
    /** The change as a fraction of the previous amount (0.2 is 20% more). */
    val fraction: BigDecimal,
)

/** A charge's price changes, newest first. */
data class PriceHistory(val status: PriceHistoryStatus, val changes: List<PriceChange>)
