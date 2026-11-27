package com.usesecuro.core.model

import kotlinx.datetime.LocalDate

/** Inclusive date range, like the web app's `from`/`to` query parameters. */
data class DateRange(
    val from: LocalDate,
    val to: LocalDate,
) {
    init {
        require(from <= to) { "from ($from) must not be after to ($to)" }
    }

    operator fun contains(date: LocalDate): Boolean = date in from..to
}
