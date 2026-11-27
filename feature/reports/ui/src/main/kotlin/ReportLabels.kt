package com.usesecuro.feature.reports.ui

import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * Short chart labels from the server's buckets: `2026-09` becomes "Sep" (or "Sep 26" when the
 * range spans years), `2026-09-26` becomes "26 Sep", `2026-W39` becomes "W39", years stay as they are.
 */
internal fun labelsFor(raw: List<String>, interval: ReportInterval, locale: Locale = Locale.getDefault()): List<String> = when (interval) {
    ReportInterval.MONTHLY -> {
        val months = raw.map { it.toYearMonthOrNull() }
        val spansYears = months.mapNotNull { it?.year }.distinct().size > 1
        val formatter = DateTimeFormatter.ofPattern(if (spansYears) "MMM yy" else "MMM", locale)
        raw.mapIndexed { i, label -> months[i]?.format(formatter) ?: label }
    }
    ReportInterval.DAILY -> {
        val formatter = DateTimeFormatter.ofPattern("d MMM", locale)
        raw.map { label -> label.toDateOrNull()?.format(formatter) ?: label }
    }
    ReportInterval.WEEKLY -> raw.map { it.substringAfter("-", it) }
    ReportInterval.YEARLY -> raw
}

private fun String.toYearMonthOrNull(): YearMonth? = try {
    YearMonth.parse(take(ISO_MONTH_LENGTH))
} catch (_: DateTimeParseException) {
    null
}

private fun String.toDateOrNull(): LocalDate? = try {
    LocalDate.parse(take(ISO_DATE_LENGTH))
} catch (_: DateTimeParseException) {
    null
}

/** `YYYY-MM` and `YYYY-MM-DD`: the month and date parts of the server's labels. */
private const val ISO_MONTH_LENGTH = 7
private const val ISO_DATE_LENGTH = 10
