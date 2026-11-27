package com.usesecuro.feature.assets.ui.detail

import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/**
 * The buy and sell markers of the value chart: for each point ([dates], oldest first), the kind of
 * the latest trade that lands on it, or `null`. A trade lands on the point nearest its date; trades
 * outside the chart's dates are left out.
 */
internal fun tradeMarkers(dates: List<LocalDate>, trades: List<AssetTrade>): List<TradeKind?> {
    val markers = MutableList<TradeKind?>(dates.size) { null }
    if (dates.isEmpty()) return markers
    // Splits change units, not money: no dot for them.
    trades.filter { it.kind != TradeKind.SPLIT && it.date >= dates.first() && it.date <= dates.last() }
        .sortedBy { it.date }.forEach { trade ->
            val days = trade.date.toEpochDays()
            markers[dates.indices.minBy { abs(dates[it].toEpochDays() - days) }] = trade.kind
        }
    return markers
}
