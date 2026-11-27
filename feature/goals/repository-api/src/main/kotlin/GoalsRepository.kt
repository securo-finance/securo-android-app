package com.usesecuro.feature.goals.repositoryapi

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

enum class GoalStatus(val wireName: String) {
    ACTIVE("active"),
    COMPLETED("completed"),
    PAUSED("paused"),
    ARCHIVED("archived"),
    ;

    companion object {
        fun fromWire(value: String): GoalStatus = entries.firstOrNull { it.wireName == value } ?: ACTIVE
    }
}

/** Where the saved amount comes from: typed by hand, or followed by Securo. */
enum class GoalTracking(val wireName: String) {
    MANUAL("manual"),
    ACCOUNT("account"),
    ASSET("asset"),
    ASSET_GROUP("asset_group"),
    NET_WORTH("net_worth"),
    ;

    companion object {
        fun fromWire(value: String): GoalTracking = entries.firstOrNull { it.wireName == value } ?: MANUAL
    }
}

/** Securo's `on_track`: progress against a straight line from the start to the target date. */
enum class GoalPace(val wireName: String) {
    ACHIEVED("achieved"),
    AHEAD("ahead"),
    ON_TRACK("on_track"),
    BEHIND("behind"),
    OVERDUE("overdue"),
    ;

    companion object {
        fun fromWire(value: String?): GoalPace? = entries.firstOrNull { it.wireName == value }
    }
}

/** A savings goal (`GoalRead`). Securo computes tracked amounts, the monthly contribution and the pace. */
data class Goal(
    val id: String,
    val name: String,
    val target: Money,
    val current: Money,
    val targetDate: LocalDate?,
    val tracking: GoalTracking,
    val accountId: String?,
    val assetId: String?,
    /** The wallet (asset group) followed. */
    val assetGroupId: String?,
    /** The linked account, asset or asset group, when [tracking] follows one. */
    val linkedName: String?,
    val status: GoalStatus,
    /** A lucide icon name, like the web (`target`, `plane`…). */
    val icon: String?,
    /** `#RRGGBB`. */
    val color: String?,
    /** How much is saved, 0 to 1 and beyond. Computed on the device, so it follows local edits. */
    val progress: Double,
    /** What to save per month to arrive on time; `null` without a target date. Stale until synced. */
    val monthlyContribution: Money?,
    /** `null` until the server computes it, and while local changes wait. */
    val pace: GoalPace?,
    val syncState: SyncState,
    val syncError: String?,
)

/** What the form edits; status changes go through [GoalsRepository.setStatus]. */
data class GoalDraft(
    val name: String,
    /** Positive. */
    val target: BigDecimal,
    val currency: CurrencyCode,
    val targetDate: LocalDate? = null,
    val tracking: GoalTracking = GoalTracking.MANUAL,
    /** Manual goals only. */
    val currentAmount: BigDecimal = BigDecimal.ZERO,
    /** Account goals only. */
    val accountId: String? = null,
    /** Asset goals only. */
    val assetId: String? = null,
    /** Wallet (asset group) goals only. */
    val assetGroupId: String? = null,
    val icon: String? = null,
    val color: String? = null,
)

enum class GoalsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    READ_ONLY,
    NOT_FOUND,
    REJECTED,
    SERVER_ERROR,
}

sealed interface GoalsResult<out T> {
    data class Success<T>(val value: T) : GoalsResult<T>

    data class Failure(val error: GoalsError, val message: String? = null) : GoalsResult<Nothing>
}

/**
 * Bridge to the goals feature. Offline-first: every goal is cached; creating, editing, pausing,
 * completing, archiving and deleting work offline and reach the server on the next sync.
 */
interface GoalsRepository {
    /** Every goal, in the server's order (position, then creation). */
    fun observeAll(): Flow<List<Goal>>

    fun observe(id: String): Flow<Goal?>

    /** Pushes local changes, then pulls every goal. */
    suspend fun refresh(): GoalsResult<Unit>

    /** Returns the new goal's id. */
    suspend fun create(draft: GoalDraft): GoalsResult<String>

    suspend fun update(id: String, draft: GoalDraft): GoalsResult<Unit>

    /** Pause, resume, complete, archive or unarchive. */
    suspend fun setStatus(id: String, status: GoalStatus)

    suspend fun delete(id: String)

    suspend fun discardLocalChanges(id: String)
}
