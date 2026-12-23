package com.usesecuro.core.charts.cartesian.data

import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The data of one layer. Series are y values at x = 0, 1, 2…; `NaN` leaves a gap. Stored as
 * primitive arrays so drawing never boxes numbers.
 */
sealed interface CartesianLayerModel {
    val series: List<FloatArray>

    /** Number of x positions: the length of the longest series. */
    val xCount: Int get() = series.maxOfOrNull { it.size } ?: 0

    /** An incomplete model added in a [CartesianChartModelProducer.Transaction]. */
    interface Partial {
        fun complete(): CartesianLayerModel
    }
}

/** Collects series in a model builder. */
open class SeriesBuilderScope internal constructor() {
    internal val collected = mutableListOf<FloatArray>()

    fun series(vararg y: Number) {
        collected += FloatArray(y.size) { y[it].toFloat() }
    }

    /** `null` values leave a gap. */
    fun series(y: Collection<Number?>) {
        collected += FloatArray(y.size).also { array -> y.forEachIndexed { i, value -> array[i] = value?.toFloat() ?: Float.NaN } }
    }

    /** `NaN` values leave a gap. The array is copied. */
    fun series(y: FloatArray) {
        collected += y.copyOf()
    }
}

class LineCartesianLayerModel internal constructor(override val series: List<FloatArray>) : CartesianLayerModel {

    class BuilderScope internal constructor() : SeriesBuilderScope()

    internal class Partial(private val series: List<FloatArray>) : CartesianLayerModel.Partial {
        override fun complete() = LineCartesianLayerModel(series)
    }

    override fun equals(other: Any?) = this === other || other is LineCartesianLayerModel && series.contentEquals(other.series)

    override fun hashCode() = series.contentHash()

    companion object {
        fun build(block: BuilderScope.() -> Unit) = LineCartesianLayerModel(BuilderScope().apply(block).collected.toList())
    }
}

class ColumnCartesianLayerModel internal constructor(override val series: List<FloatArray>) : CartesianLayerModel {

    class BuilderScope internal constructor() : SeriesBuilderScope()

    internal class Partial(private val series: List<FloatArray>) : CartesianLayerModel.Partial {
        override fun complete() = ColumnCartesianLayerModel(series)
    }

    override fun equals(other: Any?) = this === other || other is ColumnCartesianLayerModel && series.contentEquals(other.series)

    override fun hashCode() = series.contentHash()

    companion object {
        fun build(block: BuilderScope.() -> Unit) = ColumnCartesianLayerModel(BuilderScope().apply(block).collected.toList())
    }
}

/**
 * Bands between a lower and an upper series (a percentile range, a forecast's spread). Stored as
 * pairs: series 0 is the first band's lower edge, series 1 its upper edge, and so on. A day missing
 * either edge leaves a gap.
 */
class RangeCartesianLayerModel internal constructor(override val series: List<FloatArray>) : CartesianLayerModel {

    class BuilderScope internal constructor() {
        internal val collected = mutableListOf<FloatArray>()

        /** One band; `null` values leave a gap. Both edges should have the same length. */
        fun band(lower: Collection<Number?>, upper: Collection<Number?>) {
            collected += lower.toFloatArray()
            collected += upper.toFloatArray()
        }

        private fun Collection<Number?>.toFloatArray(): FloatArray =
            FloatArray(size).also { array -> forEachIndexed { i, value -> array[i] = value?.toFloat() ?: Float.NaN } }
    }

    internal class Partial(private val series: List<FloatArray>) : CartesianLayerModel.Partial {
        override fun complete() = RangeCartesianLayerModel(series)
    }

    override fun equals(other: Any?) = this === other || other is RangeCartesianLayerModel && series.contentEquals(other.series)

    override fun hashCode() = series.contentHash()

    companion object {
        fun build(block: BuilderScope.() -> Unit) = RangeCartesianLayerModel(BuilderScope().apply(block).collected.toList())
    }
}

/** Everything a [com.usesecuro.core.charts.cartesian.CartesianChart] draws. Layers take models by type, in order. */
class CartesianChartModel(
    val models: List<CartesianLayerModel>,
    val extraStore: ExtraStore = ExtraStore.Empty,
) {
    constructor(vararg models: CartesianLayerModel) : this(models.toList())

    val xCount: Int = models.maxOfOrNull { it.xCount } ?: 0

    override fun equals(other: Any?) = this === other || other is CartesianChartModel && models == other.models && extraStore == other.extraStore

    override fun hashCode() = models.hashCode() * 31 + extraStore.hashCode()
}

/**
 * Feeds a chart host with data prepared off the main thread, like Vico's producer:
 * ```
 * producer.runTransaction {
 *     lineModel { series(1, 4, 2) }
 *     extras { it[LabelsKey] = labels }
 * }
 * ```
 * Hosts animate from the old model to the new one; an equal model is ignored.
 */
class CartesianChartModelProducer {
    private val mutex = Mutex()
    private val state = MutableStateFlow<CartesianChartModel?>(null)

    /** The latest model; `null` before the first transaction. */
    val model: StateFlow<CartesianChartModel?> = state.asStateFlow()

    suspend fun runTransaction(block: Transaction.() -> Unit) {
        withContext(Dispatchers.Default) {
            mutex.withLock { state.value = Transaction().apply(block).build() }
        }
    }

    class Transaction internal constructor() {
        private val partials = mutableListOf<CartesianLayerModel.Partial>()
        private val extraStore = MutableExtraStore()

        fun add(partial: CartesianLayerModel.Partial) {
            partials += partial
        }

        fun extras(block: (MutableExtraStore) -> Unit) = block(extraStore)

        internal fun build() = CartesianChartModel(partials.map { it.complete() }, extraStore.snapshot())
    }
}

fun CartesianChartModelProducer.Transaction.lineModel(block: LineCartesianLayerModel.BuilderScope.() -> Unit) =
    add(LineCartesianLayerModel.Partial(LineCartesianLayerModel.BuilderScope().apply(block).collected.toList()))

fun CartesianChartModelProducer.Transaction.columnModel(block: ColumnCartesianLayerModel.BuilderScope.() -> Unit) =
    add(ColumnCartesianLayerModel.Partial(ColumnCartesianLayerModel.BuilderScope().apply(block).collected.toList()))

fun CartesianChartModelProducer.Transaction.rangeModel(block: RangeCartesianLayerModel.BuilderScope.() -> Unit) =
    add(RangeCartesianLayerModel.Partial(RangeCartesianLayerModel.BuilderScope().apply(block).collected.toList()))

private fun List<FloatArray>.contentEquals(other: List<FloatArray>): Boolean =
    size == other.size && indices.all { this[it].contentEquals(other[it]) }

private fun List<FloatArray>.contentHash(): Int = fold(1) { hash, array -> hash * HASH_MULTIPLIER + array.contentHashCode() }

/** The usual prime for combining hash codes. */
private const val HASH_MULTIPLIER = 31
