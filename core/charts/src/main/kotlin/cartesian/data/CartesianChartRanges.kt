package com.usesecuro.core.charts.cartesian.data

import com.usesecuro.core.charts.cartesian.CartesianMeasuringContext
import com.usesecuro.core.charts.common.data.ExtraStore
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** The visible x and y ranges. x runs over indices; y is shared by all layers. */
data class CartesianChartRanges(
    val minX: Double,
    val maxX: Double,
    val minY: Double,
    val maxY: Double,
) {
    val yLength: Double get() = maxY - minY
}

/** Chooses the y range from the data's minimum and maximum. Mirrors Vico's `CartesianLayerRangeProvider`. */
interface CartesianLayerRangeProvider {
    fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double

    fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double

    companion object {
        /** Always includes zero: the right choice for amounts drawn as columns. */
        fun auto(): CartesianLayerRangeProvider = Auto

        /** Fixed bounds; `null` falls back to [auto]. */
        fun fixed(minY: Double? = null, maxY: Double? = null): CartesianLayerRangeProvider {
            val fixedMin = minY
            val fixedMax = maxY
            return object : CartesianLayerRangeProvider {
                override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore) = fixedMin ?: Auto.getMinY(minY, maxY, extraStore)

                override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore) = fixedMax ?: Auto.getMaxY(minY, maxY, extraStore)
            }
        }

        /**
         * Hugs the data, so small moves in a large balance stay visible (a line starting at zero
         * would look flat). Not in Vico; built on the same interface.
         */
        fun fitted(): CartesianLayerRangeProvider = Fitted
    }

    private object Auto : CartesianLayerRangeProvider {
        override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore) = minOf(minY, 0.0)

        override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore) =
            if (minY == 0.0 && maxY == 0.0) 1.0 else maxOf(maxY, 0.0)
    }

    private object Fitted : CartesianLayerRangeProvider {
        override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore) = minY

        override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore) = maxY
    }
}

/** Turns an axis or marker value into text. Mirrors Vico's `CartesianValueFormatter`. */
fun interface CartesianValueFormatter {
    fun format(context: CartesianMeasuringContext, value: Double): CharSequence

    companion object {
        /** `1,234.5` in the default locale. */
        fun decimal(pattern: String = "#,##0.##"): CartesianValueFormatter {
            val format = DecimalFormat(pattern)
            return CartesianValueFormatter { _, value -> format.format(value) }
        }
    }
}

/** A y range rounded outwards to "nice" steps (1, 2, 2.5, 5 × 10ⁿ), with its gridline values. */
internal class NiceScale(val min: Double, val max: Double, val ticks: DoubleArray)

internal fun niceScale(min: Double, max: Double, targetTickCount: Int): NiceScale {
    var low = if (min.isFinite()) min else 0.0
    var high = if (max.isFinite()) max else 0.0
    if (high - low < EPSILON) {
        // A flat series: open a band around it so it draws in the middle.
        val pad = if (abs(low) < EPSILON) 1.0 else abs(low) * FLAT_RANGE_PADDING
        low -= pad
        high += pad
    }
    val count = targetTickCount.coerceAtLeast(MIN_TICKS)
    val step = niceNumber((high - low) / (count - 1))
    val niceMin = floor(low / step + EPSILON) * step
    val niceMax = ceil(high / step - EPSILON) * step
    val tickCount = ((niceMax - niceMin) / step).roundToInt() + 1
    return NiceScale(niceMin, niceMax, DoubleArray(tickCount) { niceMin + it * step })
}

internal fun niceNumber(value: Double): Double {
    val exponent = floor(log10(value))
    val magnitude = 10.0.pow(exponent)
    val fraction = value / magnitude
    val nice = when {
        fraction <= 1.0 -> 1.0
        fraction <= 2.0 -> 2.0
        fraction <= NICE_QUARTER -> NICE_QUARTER
        fraction <= NICE_HALF -> NICE_HALF
        else -> NICE_WHOLE
    }
    return nice * magnitude
}

private const val EPSILON = 1e-9

/** A flat series gets 10% of its value above and below. */
private const val FLAT_RANGE_PADDING = 0.1

/** Nice steps within a power of ten: 1, 2, 2.5, 5 and 10. */
private const val NICE_QUARTER = 2.5
private const val NICE_HALF = 5.0
private const val NICE_WHOLE = 10.0

/** An axis needs at least its two ends. */
internal const val MIN_TICKS = 2
