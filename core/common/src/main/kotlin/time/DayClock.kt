package com.usesecuro.core.common.time

import kotlinx.datetime.LocalDate

/** Today's date, injected so tests can fix the day (like [MonthClock] fixes the month). */
fun interface DayClock {
    fun today(): LocalDate
}
