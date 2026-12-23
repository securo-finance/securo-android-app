package com.usesecuro.feature.dashboard.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.Money
import com.usesecuro.feature.dashboard.repositoryapi.BalanceHistory
import kotlinx.datetime.LocalDate
import java.math.RoundingMode
import java.util.Currency

/**
 * The "Balance evolution" card, as the web draws it: the month's change since it opened, against
 * the median of past months and their middle 50%, or against the one past month there is. Each
 * list has one entry per day (index 0 is day 1); `null` leaves a gap.
 */
@Immutable
internal data class BalanceFlow(
    val current: List<Money?>,
    /** The median of past months, or the single month compared with ([comparisonMonth]). */
    val reference: List<Money?>,
    val lowerQuartile: List<Money?>,
    val upperQuartile: List<Money?>,
    /** Set when the month is compared with one past month only (drawn dashed, named in the legend). */
    val comparisonMonth: LocalDate?,
    /** The change on the last day with a balance: the header's "Period change". */
    val periodChange: Money,
    /** The sentence under the chart; `null` when that day has nothing to compare with. */
    val footer: BalanceFlowFooter?,
) {
    /** Whether any day has a middle 50% to shade (three or more past months). */
    val hasBand: Boolean
        get() = lowerQuartile.indices.any { lowerQuartile[it] != null && upperQuartile.getOrNull(it) != null }
}

/** "Day [day]: cumulative change is [delta] above the median ([reference])." */
@Immutable
internal data class BalanceFlowFooter(
    val day: Int,
    val reference: Money,
    /** How far from [reference], always positive. */
    val delta: Money,
    val direction: Direction,
) {
    enum class Direction { ABOVE, BELOW, EQUAL }
}

/** The card's figures, or `null` when the month has no balance yet (the card isn't shown). */
internal fun BalanceHistory.toBalanceFlow(): BalanceFlow? {
    val lastIndex = currentChange.indexOfLast { it != null }
    if (lastIndex < 0) return null
    val periodChange = currentChange[lastIndex]!!
    val reference = comparison ?: baseline.map { it.median }
    val footer = reference.getOrNull(lastIndex)?.let { ref -> footer(lastIndex + 1, periodChange, ref) }
    return BalanceFlow(
        current = currentChange,
        reference = reference,
        lowerQuartile = baseline.map { it.lowerQuartile },
        upperQuartile = baseline.map { it.upperQuartile },
        comparisonMonth = comparisonMonth.takeIf { comparison != null },
        periodChange = periodChange,
        footer = footer,
    )
}

/**
 * Like the web, a difference too small to show in the currency's own decimals (a yen has none) is
 * "equal", so the sentence never says "0.00 above".
 */
private fun footer(day: Int, current: Money, reference: Money): BalanceFlowFooter {
    val digits = runCatching { Currency.getInstance(current.currency.value).defaultFractionDigits }
        .getOrNull()?.takeIf { it >= 0 }?.coerceAtMost(Money.SCALE) ?: Money.SCALE
    val delta = (current.amount - reference.amount).setScale(digits, RoundingMode.HALF_EVEN)
    val direction = when (delta.signum()) {
        1 -> BalanceFlowFooter.Direction.ABOVE
        -1 -> BalanceFlowFooter.Direction.BELOW
        else -> BalanceFlowFooter.Direction.EQUAL
    }
    return BalanceFlowFooter(day, reference, Money(delta.abs().setScale(Money.SCALE), current.currency), direction)
}
