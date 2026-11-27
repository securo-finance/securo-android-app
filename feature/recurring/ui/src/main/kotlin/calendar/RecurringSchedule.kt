package com.usesecuro.feature.recurring.ui.calendar

import com.usesecuro.core.common.unit.DAYS_PER_WEEK
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.time.DayOfWeek
import java.time.LocalDate as JavaDate

/**
 * The dates this rule will still create a transaction on within [from] (inclusive) and [until]
 * (exclusive), as Securo projects them on its transactions calendar (`get_occurrences_in_range` from
 * `next_occurrence`, in `transaction_calendar_service.py`):
 *
 * - paused rules (and those past their end date, which Securo turns off) have none;
 * - the schedule continues from the next occurrence: earlier ones were already created or matched;
 * - monthly, quarterly, semiannual and yearly dates keep the pinned day ([RecurringTransaction.dayOfMonth],
 *   else the start date's day), clamped in shorter months and back to it in longer ones;
 * - the end date is inclusive and compares the scheduled date, before any weekend move;
 * - a weekend date moves to the previous Friday or next Monday when the rule says so, which can move
 *   it across the range's edges.
 *
 * A rule changed on the device and not synced yet starts where Securo will put it: the first
 * scheduled date from the start date that isn't before its last known next occurrence.
 */
internal fun RecurringTransaction.occurrencesBetween(from: LocalDate, until: LocalDate): List<LocalDate> {
    if (!isActive) return emptyList()
    val day = dayOfMonth ?: startDate.day
    val end = endDate?.toJavaLocalDate()
    val rangeStart = from.toJavaLocalDate()
    val rangeEnd = until.toJavaLocalDate()
    // A weekend move shifts a date by up to two days, so dates just outside the range are looked at too.
    val scanStart = rangeStart.minusDays(WEEKEND_MARGIN_DAYS)
    val scanEnd = rangeEnd.plusDays(WEEKEND_MARGIN_DAYS)
    var current = scheduleStart().toJavaLocalDate()
    while (current < scanStart) {
        if (end != null && current > end) return emptyList()
        current = frequency.advance(current, day)
    }
    val dates = mutableListOf<LocalDate>()
    while (current < scanEnd && dates.size <= MAX_OCCURRENCES) {
        if (end != null && current > end) break
        val effective = weekendAdjustment.adjust(current)
        if (effective >= rangeStart && effective < rangeEnd) dates += effective.toKotlinLocalDate()
        current = frequency.advance(current, day)
    }
    return dates
}

/** Where the schedule continues: the server's next occurrence, or where Securo will put it after a local change. */
private fun RecurringTransaction.scheduleStart(): LocalDate {
    val next = nextOccurrence ?: startDate
    if (syncState == SyncState.SYNCED) return next
    // Securo's _first_occurrence_on_or_after: from the start date, never behind the previous pointer.
    val floor = next.toJavaLocalDate()
    val day = dayOfMonth ?: startDate.day
    var current = startDate.toJavaLocalDate()
    while (current < floor) current = frequency.advance(current, day)
    return current.toKotlinLocalDate()
}

/** Securo's `_advance_date`: weeks for weekly schedules, calendar months (clamped to [day]) for the rest. */
internal fun RecurringFrequency.advance(current: JavaDate, day: Int): JavaDate = when (this) {
    RecurringFrequency.WEEKLY -> current.plusWeeks(1)
    RecurringFrequency.BIWEEKLY -> current.plusWeeks(2)
    RecurringFrequency.MONTHLY -> current.plusMonthsOn(1, day)
    RecurringFrequency.QUARTERLY -> current.plusMonthsOn(QUARTER_MONTHS, day)
    RecurringFrequency.SEMIANNUAL -> current.plusMonthsOn(HALF_YEAR_MONTHS, day)
    RecurringFrequency.YEARLY -> current.plusMonthsOn(YEAR_MONTHS, day)
}

private fun JavaDate.plusMonthsOn(months: Long, day: Int): JavaDate {
    val target = withDayOfMonth(1).plusMonths(months)
    return target.withDayOfMonth(minOf(day, target.lengthOfMonth()))
}

/** Securo's `adjust_weekend_date`: only the transaction's date moves, never the schedule. */
internal fun WeekendAdjustment.adjust(date: JavaDate): JavaDate {
    val weekday = date.dayOfWeek
    if (this == WeekendAdjustment.NONE || weekday < DayOfWeek.SATURDAY) return date
    return when (this) {
        WeekendAdjustment.PREVIOUS_FRIDAY -> date.minusDays((weekday.value - DayOfWeek.FRIDAY.value).toLong())
        else -> date.plusDays((DAYS_PER_WEEK + 1 - weekday.value).toLong())
    }
}

private const val WEEKEND_MARGIN_DAYS = 2L
private const val QUARTER_MONTHS = 3L
private const val HALF_YEAR_MONTHS = 6L
private const val YEAR_MONTHS = 12L

/** Securo stops collecting after this many in one range (weekly rules give at most a few a month). */
private const val MAX_OCCURRENCES = 200
