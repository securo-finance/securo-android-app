package com.usesecuro.core.common.time

import kotlinx.datetime.LocalDate

/**
 * Today's month (its first day), for the month screens. Injected so tests can fix the month:
 * read from the system clock, a test written in September fails once October comes.
 */
fun interface MonthClock {
    fun currentMonth(): LocalDate
}
