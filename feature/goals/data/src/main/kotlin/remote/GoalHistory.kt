package com.usesecuro.feature.goals.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.goals.repositoryapi.GoalHistory
import com.usesecuro.feature.goals.repositoryapi.GoalHistoryNote
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

@Serializable
internal data class HistoryAccountDto(
    val currency: String,
    val type: String,
    @SerialName("connection_id") val connectionId: String? = null,
)

@Serializable
internal data class HistoryAssetDto(val currency: String)

@Serializable
internal data class BalancePointDto(val date: String, @Serializable(with = BigDecimalSerializer::class) val balance: BigDecimal)

@Serializable
internal data class ValuePointDto(val date: String, @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal)

@Serializable
internal data class NetWorthDto(val trend: List<NetWorthPointDto> = emptyList(), val meta: NetWorthMetaDto)

@Serializable
internal data class NetWorthPointDto(val date: String, @Serializable(with = BigDecimalSerializer::class) val value: BigDecimal)

@Serializable
internal data class NetWorthMetaDto(val currency: String)

/** What a goal follows, for its history: the web's `goal-history` (no endpoint of its own). */
data class HistorySource(
    val goalId: String,
    val tracking: GoalTracking,
    val accountId: String?,
    val assetId: String?,
    val assetGroupId: String?,
    val currency: String,
)

/**
 * The goal's amounts from shortly before it was created ([HISTORY_YEARS] at most) to [today], like
 * the web: an account's balances (a bank-connected card or loan counts what's owed as positive), an
 * asset's value trend, or the weekly net worth (of a wallet, or all). In another currency than the
 * goal's, there is no history rather than a guessed conversion.
 */
internal suspend fun GoalsApi.history(source: HistorySource, today: LocalDate): GoalHistory {
    if (source.tracking == GoalTracking.MANUAL) return GoalHistory(emptyList(), GoalHistoryNote.MANUAL)
    val created = goal(source.goalId).createdAt.take(ISO_DATE_LENGTH).let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val start = maxOf(created?.minus(DatePeriod(days = 1)) ?: today, today.minus(DatePeriod(years = HISTORY_YEARS)))
    val points: List<Pair<LocalDate, BigDecimal>> = when (source.tracking) {
        GoalTracking.ACCOUNT -> {
            val id = source.accountId ?: return missing()
            val account = account(id)
            if (account.currency != source.currency) return GoalHistory(emptyList(), GoalHistoryNote.CURRENCY)
            val owed = account.connectionId != null && (account.type == "credit_card" || account.type == "loan")
            balanceHistory(id, start.toString(), today.toString()).mapNotNull { point ->
                point.date.toDate()?.let { it to if (owed) point.balance.negate() else point.balance }
            }
        }

        GoalTracking.ASSET -> {
            val id = source.assetId ?: return missing()
            if (asset(id).currency != source.currency) return GoalHistory(emptyList(), GoalHistoryNote.CURRENCY)
            valueTrend(id, monthsBetween(start, today)).mapNotNull { point -> point.date.toDate()?.let { it to point.amount } }
        }

        GoalTracking.ASSET_GROUP, GoalTracking.NET_WORTH -> {
            val groups = if (source.tracking == GoalTracking.ASSET_GROUP) listOf(source.assetGroupId ?: return missing()) else null
            val report = netWorth(WEEKLY, start.toString(), today.toString(), groups)
            if (report.meta.currency != source.currency) return GoalHistory(emptyList(), GoalHistoryNote.CURRENCY)
            report.trend.mapNotNull { point -> point.date.weekToDate(today)?.let { it to point.value } }
        }

        GoalTracking.MANUAL -> emptyList()
    }
    val kept = points.filter { it.first in start..today }.associate { it }.toSortedMap().map { it.key to it.value }
    return GoalHistory(kept, GoalHistoryNote.MISSING.takeIf { kept.isEmpty() })
}

private fun missing() = GoalHistory(emptyList(), GoalHistoryNote.MISSING)

private fun String.toDate(): LocalDate? = runCatching { LocalDate.parse(take(ISO_DATE_LENGTH)) }.getOrNull()

/** An ISO week (`2026-W48`) as its Monday, or [today] for the week under way; a date stays a date. */
internal fun String.weekToDate(today: LocalDate): LocalDate? {
    val match = WEEK.matchEntire(this) ?: return toDate()
    val (year, week) = match.destructured
    val monday = java.time.LocalDate.of(year.toInt(), 1, FOURTH_OF_JANUARY)
        .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, week.toLong())
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val day = LocalDate(monday.year, monday.monthValue, monday.dayOfMonth)
    return if (today >= day && today < day.plusDays(DAYS_PER_WEEK)) today else day
}

private fun LocalDate.plusDays(days: Int) = LocalDate.fromEpochDays(toEpochDays() + days)

private fun monthsBetween(start: LocalDate, end: LocalDate): Int =
    ((end.year - start.year) * MONTHS_PER_YEAR + (end.month.ordinal - start.month.ordinal) + 1).coerceIn(1, MAX_TREND_MONTHS)

private val WEEK = Regex("""^(\d{4})-W(\d{2})$""")
private const val WEEKLY = "weekly"
private const val HISTORY_YEARS = 10
private const val ISO_DATE_LENGTH = 10
private const val FOURTH_OF_JANUARY = 4
private const val DAYS_PER_WEEK = 7
private const val MONTHS_PER_YEAR = 12

/** The web asks for at most ten years of an asset's trend. */
private const val MAX_TREND_MONTHS = 120
