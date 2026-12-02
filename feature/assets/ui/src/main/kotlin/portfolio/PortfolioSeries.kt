package com.usesecuro.feature.assets.ui.portfolio

import kotlinx.datetime.plus
import kotlinx.datetime.minus
import kotlinx.datetime.DatePeriod
import com.usesecuro.feature.assets.repositoryapi.InvestedPoint
import com.usesecuro.feature.assets.ui.R
import kotlinx.datetime.daysUntil
import kotlinx.datetime.DateTimeUnit
import androidx.compose.runtime.Immutable
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.PortfolioTrend
import kotlinx.datetime.LocalDate

internal enum class PortfolioGrouping { WALLET, ASSET }

/** One band or line of the portfolio chart; [color] is `#RRGGBB`. */
@Immutable
internal data class PortfolioSeries(
    val key: String,
    val name: String?,
    val color: String,
    val values: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as PortfolioSeries

        if (key != other.key) return false
        if (name != other.name) return false
        if (color != other.color) return false
        if (!values.contentEquals(other.values)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = key.hashCode()
        result = 31 * result + (name?.hashCode() ?: 0)
        result = 31 * result + color.hashCode()
        result = 31 * result + values.contentHashCode()
        return result
    }
}

@Immutable
internal data class PortfolioChartData(
    val dates: List<LocalDate>,
    val series: List<PortfolioSeries>,
    val totals: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as PortfolioChartData

        if (dates != other.dates) return false
        if (series != other.series) return false
        if (!totals.contentEquals(other.totals)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = dates.hashCode()
        result = 31 * result + series.hashCode()
        result = 31 * result + totals.contentHashCode()
        return result
    }
}

/** The web's palette for "by asset". */
internal val PortfolioPalette = listOf(
    "#6366F1",
    "#F59E0B",
    "#10B981",
    "#EC4899",
    "#8B5CF6",
    "#F43F5E",
    "#0EA5E9",
    "#14B8A6",
    "#F97316",
    "#84CC16"
)

/** Key of the band for holdings without a wallet; its [PortfolioSeries.name] is `null` (the UI names it). */
internal const val UNGROUPED = "ungrouped"

/** The holdings without a wallet, in the chart and the allocation. */
internal const val UNGROUPED_COLOR = "#64748B"

/**
 * The chart's series by wallet (in the wallets' order, then holdings without one) or by holding, over
 * at most [maxPoints] dates evenly spread in time (the first and last included).
 */
internal fun buildPortfolioChart(
    trend: PortfolioTrend,
    groups: List<AssetGroup>,
    grouping: PortfolioGrouping,
    maxPoints: Int = 90
): PortfolioChartData {
    val points = trend.points
    if (points.isEmpty()) return PortfolioChartData(emptyList(), emptyList(), FloatArray(0))
    // Evenly spread in time, each date carrying the last value known by then: the x axis is
    // positional, so sampling by point index (most points fell in the last weeks) squeezed years
    // into a corner and repeated the same month label ("Nov 26, Nov 26, Nov 26").
    val first = points.first().date
    val last = points.last().date
    val days = first.daysUntil(last)
    val count = minOf(maxPoints, days + 1).coerceAtLeast(1)
    val dates = if (count == 1) {
        listOf(last)
    } else {
        (0 until count).map {
            first.plus(
                (it.toLong() * days / (count - 1)).toInt(),
                DateTimeUnit.DAY
            )
        }
    }
    var cursor = 0
    val sampled = dates.map { date ->
        while (cursor + 1 < points.size && points[cursor + 1].date <= date) cursor++
        points[cursor].copy(date = date)
    }

    fun series(key: String, name: String?, color: String, ids: Set<String>) = PortfolioSeries(
        key = key,
        name = name,
        color = color,
        values = FloatArray(sampled.size) { i ->
            ids.sumOf { id ->
                sampled[i].values[id]?.toDouble() ?: 0.0
            }.toFloat()
        },
    )

    val series = when (grouping) {
        PortfolioGrouping.ASSET -> trend.assets.mapIndexed { index, asset ->
            series(
                asset.id,
                asset.name,
                PortfolioPalette[index % PortfolioPalette.size],
                setOf(asset.id)
            )
        }

        PortfolioGrouping.WALLET -> {
            val known = groups.map { it.id }.toSet()
            val byWallet = groups.mapNotNull { group ->
                val ids = trend.assets.filter { it.groupId == group.id }.map { it.id }.toSet()
                if (ids.isEmpty()) null else series(group.id, group.name, group.color, ids)
            }
            val loose =
                trend.assets.filter { it.groupId == null || it.groupId !in known }.map { it.id }
                    .toSet()
            byWallet + listOfNotNull(
                if (loose.isEmpty()) null else series(
                    UNGROUPED,
                    null,
                    UNGROUPED_COLOR,
                    loose
                )
            )
        }
    }
    return PortfolioChartData(
        sampled.map { it.date },
        series,
        FloatArray(sampled.size) { sampled[it].total.toFloat() })
}

/** Running sums for the stacked view: the first series at the bottom, the last on top. */
internal fun stack(series: List<PortfolioSeries>): List<FloatArray> {
    val result = ArrayList<FloatArray>(series.size)
    var running: FloatArray? = null
    for (item in series) {
        val next = FloatArray(item.values.size) { item.values[it] + (running?.get(it) ?: 0f) }
        result += next
        running = next
    }
    return result
}

/** The web's periods for the portfolio chart (Securo 0.24): the last months up to today, or all of it. */
internal enum class PortfolioRange(val labelRes: Int, private val months: Int?) {
    MONTHS_3(R.string.feature_assets_ui_period_3m, 3),
    MONTHS_6(R.string.feature_assets_ui_period_6m, 6),
    YEAR_TO_DATE(R.string.feature_assets_ui_period_ytd, null),
    YEAR_1(R.string.feature_assets_ui_period_1y, 12),
    YEARS_3(R.string.feature_assets_ui_period_3y, 36),
    YEARS_5(R.string.feature_assets_ui_period_5y, 60),
    ALL(R.string.feature_assets_ui_range_all, null),
    ;

    /** The first day shown; `null` for all of it. */
    fun from(today: LocalDate): LocalDate? = when {
        this == ALL -> null
        this == YEAR_TO_DATE -> LocalDate(today.year, 1, 1)
        else -> today.minus(DatePeriod(months = months ?: 0))
    }
}

/**
 * The trend from [from] to [to], as the web slices it: Securo sends only the days a value changed,
 * so the last row before [from] is carried onto [from], and the last one in the window runs flat to
 * [to]. All of it for a `null` [from].
 */
internal fun PortfolioTrend.window(from: LocalDate?, to: LocalDate): PortfolioTrend {
    if (from == null || points.isEmpty()) return this
    val sorted = points.sortedBy { it.date }
    val before = sorted.lastOrNull { it.date < from }
    val inside = sorted.filter { it.date in from..to }
    val sliced = buildList {
        if (before != null && (inside.isEmpty() || inside.first().date > from)) add(before.copy(date = from))
        addAll(inside)
        lastOrNull()?.takeIf { it.date < to }?.let { add(it.copy(date = to)) }
    }
    return copy(points = sliced)
}

/**
 * The net invested amount on each of [dates], as the web merges it: the last point dated on or
 * before the day, 0 before the first.
 */
internal fun investedOn(dates: List<LocalDate>, points: List<InvestedPoint>): FloatArray {
    var next = 0
    var current = 0f
    return FloatArray(dates.size) { index ->
        while (next < points.size && points[next].date <= dates[index]) {
            current = points[next].amount.toFloat()
            next++
        }
        current
    }
}
