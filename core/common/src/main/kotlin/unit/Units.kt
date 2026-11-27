package com.usesecuro.core.common.unit

/** Bytes in a kibibyte, the unit file sizes are shown and limited in. */
const val BYTES_PER_KB = 1024L

/** Bytes in a mebibyte. */
const val BYTES_PER_MB = BYTES_PER_KB * 1024

/** Buffer size for copying streams in chunks. */
const val COPY_BUFFER_BYTES = 64 * 1024

/** Days in a week: calendar rows and "due this week". */
const val DAYS_PER_WEEK = 7

/** Months in a year. */
const val MONTHS_PER_YEAR = 12

/** Milliseconds in a minute, for "updated N minutes ago". */
const val MILLIS_PER_MINUTE = 60_000L

/** Minutes in an hour. */
const val MINUTES_PER_HOUR = 60

/** Milliseconds in a second. */
const val MILLIS_PER_SECOND = 1_000L

/** Valid day-of-month numbers in forms (a rule's day, a card's closing day). */
val DAYS_OF_MONTH = 1..31

/** Decimal places kept when dividing amounts into a ratio (shares, progress, changes). */
const val RATIO_SCALE = 6

/** A percentage's whole: 100%. */
const val PERCENT_WHOLE = 100

/** Digits a day-of-month field takes: up to 31. */
const val DAY_OF_MONTH_DIGITS = 2
