package com.usesecuro.feature.reports.ui.plugin

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.reports.repositoryapi.ValueFormat
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** [value] as a plugin report's [format] reads, as on the web: amounts in [currency], numbers up to two decimals, percentages up to one. */
internal fun formatPluginValue(value: Double, format: ValueFormat, currency: String, locale: Locale): String = when (format) {
    ValueFormat.CURRENCY -> moneyOf(value, currency)?.format(locale) ?: plainNumber(value, MAX_NUMBER_DECIMALS, locale)
    ValueFormat.PERCENT -> plainNumber(value, MAX_PERCENT_DECIMALS, locale) + "%"
    ValueFormat.NUMBER, ValueFormat.TEXT, ValueFormat.DATE -> plainNumber(value, MAX_NUMBER_DECIMALS, locale)
}

/** A table cell: numbers formatted like [formatPluginValue], words and dates as the plugin wrote them. */
internal fun formatPluginCell(raw: String?, format: ValueFormat, currency: String, locale: Locale): String {
    if (raw == null) return ""
    if (format == ValueFormat.DATE) return formatPluginDate(raw, locale)
    if (format == ValueFormat.TEXT) return raw
    return raw.toDoubleOrNull()?.let { formatPluginValue(it, format, currency, locale) } ?: raw
}

/** An ISO date (`2026-11-03`) as the phone writes dates; anything else as the plugin wrote it. */
internal fun formatPluginDate(raw: String, locale: Locale): String =
    runCatching { java.time.LocalDate.parse(raw).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }
        .getOrDefault(raw)

/** A chart's x label: months (`2026-06`) and dates read as on the phone, other labels as they are. */
internal fun formatAxisLabel(raw: String, xFormat: String, locale: Locale): String = when (xFormat) {
    "month" -> runCatching { YearMonth.parse(raw).format(DateTimeFormatter.ofPattern("LLL yyyy", locale)) }.getOrDefault(raw)
    "date" -> formatPluginDate(raw, locale)
    else -> raw
}

/** Amounts and plain numbers hide in privacy mode; percentages and words don't. */
internal val ValueFormat.isPrivate: Boolean get() = this == ValueFormat.CURRENCY || this == ValueFormat.NUMBER

/** [value] in [currency], or `null` when the plugin named no real currency. */
internal fun moneyOf(value: Double, currency: String): Money? = runCatching {
    java.util.Currency.getInstance(currency)
    Money(BigDecimal.valueOf(value).setScale(Money.SCALE, RoundingMode.HALF_EVEN), CurrencyCode(currency))
}.getOrNull()

/** Each value's share of the largest one, for bars (0 to 1). */
internal fun sharesOf(values: List<Double>): List<Float> {
    val max = values.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0
    return values.map { if (max == 0.0) 0f else (kotlin.math.abs(it) / max).toFloat() }
}

private fun plainNumber(value: Double, decimals: Int, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = decimals
        minimumFractionDigits = 0
    }.format(value)

private const val MAX_NUMBER_DECIMALS = 2
private const val MAX_PERCENT_DECIMALS = 1
