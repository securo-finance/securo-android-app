package com.usesecuro.feature.reports.ui

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import com.usesecuro.core.common.unit.MONTHS_PER_YEAR
import com.usesecuro.feature.reports.repositoryapi.ReportRange

/** A report's window as dates, both included. */
internal data class Period(val from: LocalDate, val to: LocalDate)

/** The dates [range] covers on [today], as Securo reads it (months end today, starting on a month's first day). */
internal fun periodOf(range: ReportRange, today: LocalDate): Period = when (range) {
    is ReportRange.Custom -> Period(range.from, range.to)
    is ReportRange.Days -> Period(today.minus(DatePeriod(days = range.count - 1)), today)
    ReportRange.YearToDate -> Period(LocalDate(today.year, 1, 1), today)
    is ReportRange.Months -> Period(
        firstOfMonth(today).minus(DatePeriod(months = range.count - 1)),
        today
    )
}

/** Securo 0.16.6's "This month": its first day to today. */
internal fun thisMonth(today: LocalDate): Period = Period(firstOfMonth(today), today)

/** Securo 0.16.6's "Last month": the whole month before this one. */
internal fun lastMonth(today: LocalDate): Period {
    val first = firstOfMonth(today).minus(DatePeriod(months = 1))
    return Period(first, firstOfMonth(today).minus(DatePeriod(days = 1)))
}

/** A year picked from the range selector: January to December, ending no later than today. */
internal fun yearPeriod(year: Int, today: LocalDate): Period =
    Period(
        LocalDate(year, 1, 1),
        minOf(LocalDate(year + 1, 1, 1).minus(DatePeriod(days = 1)), today)
    )

/** The years the year picker offers, newest first: this one and the nine before it. */
internal fun pickableYears(today: LocalDate): List<Int> =
    (0 until YEARS_TO_PICK).map { today.year - it }

/**
 * The window before or after [period], of the same length (Securo 0.16.6's period arrows): whole
 * months when it starts on a month's first day and ends on a month's last day or today, else days.
 * Never past today; `null` going forward from a window that already ends today.
 */
internal fun shiftedPeriod(period: Period, forward: Boolean, today: LocalDate): Period? {
    if (forward && period.to >= today) return null
    val endsOnMonth = period.to == today || period.to.plus(DatePeriod(days = 1)).day == 1
    val shifted = if (period.from.day == 1 && endsOnMonth) {
        val months = monthsBetween(period.from, period.to) + 1
        val from = period.from.plus(DatePeriod(months = if (forward) months else -months))
        Period(from, from.plus(DatePeriod(months = months)).minus(DatePeriod(days = 1)))
    } else {
        val days = period.from.daysUntil(period.to) + 1
        val step = DatePeriod(days = if (forward) days else -days)
        Period(period.from.plus(step), period.to.plus(step))
    }
    return shifted.copy(to = minOf(shifted.to, today))
}

private fun firstOfMonth(date: LocalDate) = LocalDate(date.year, date.month, 1)

private fun monthsBetween(from: LocalDate, to: LocalDate) =
    (to.year - from.year) * MONTHS_PER_YEAR + (to.month.ordinal - from.month.ordinal)

/** How many years back the year picker reaches, this one included (reports reach ten years back). */
private const val YEARS_TO_PICK = 10
