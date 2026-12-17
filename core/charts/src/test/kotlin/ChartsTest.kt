package com.usesecuro.core.charts

import com.usesecuro.core.charts.cartesian.data.CartesianChartModelProducer
import com.usesecuro.core.charts.cartesian.data.CartesianLayerRangeProvider
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.columnModel
import com.usesecuro.core.charts.cartesian.data.lineModel
import com.usesecuro.core.charts.cartesian.data.RangeCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.niceScale
import com.usesecuro.core.charts.cartesian.data.rangeModel
import com.usesecuro.core.charts.cartesian.layer.bandSegments
import com.usesecuro.core.charts.common.ValueTransition
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.pie.PieChartModel
import com.usesecuro.core.charts.pie.pieSliceAt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartsTest {

    // --- Scale ---

    @Test
    fun scaleRoundsOutwardToNiceSteps() {
        val scale = niceScale(0.0, 1234.0, 5)

        assertEquals(0.0, scale.min, 0.0)
        assertEquals(1500.0, scale.max, 0.0)
        assertArrayEquals(doubleArrayOf(0.0, 500.0, 1000.0, 1500.0), scale.ticks, 1e-9)
    }

    @Test
    fun scaleHandlesNegativeAndFlatData() {
        val negative = niceScale(-320.0, 80.0, 5)
        assertEquals(-400.0, negative.min, 1e-9)
        assertEquals(100.0, negative.max, 1e-9)
        assertTrue(negative.ticks.any { it == 0.0 })

        val flat = niceScale(50.0, 50.0, 5)
        assertTrue(flat.min < 50.0 && flat.max > 50.0)
    }

    @Test
    fun rangeProvidersIncludeZeroOrHugTheData() {
        val auto = CartesianLayerRangeProvider.auto()
        assertEquals(0.0, auto.getMinY(900.0, 1000.0, ExtraStore.Empty), 0.0)
        assertEquals(1.0, auto.getMaxY(0.0, 0.0, ExtraStore.Empty), 0.0)

        val fitted = CartesianLayerRangeProvider.fitted()
        assertEquals(900.0, fitted.getMinY(900.0, 1000.0, ExtraStore.Empty), 0.0)

        val fixed = CartesianLayerRangeProvider.fixed(maxY = 2000.0)
        assertEquals(0.0, fixed.getMinY(900.0, 1000.0, ExtraStore.Empty), 0.0)
        assertEquals(2000.0, fixed.getMaxY(900.0, 1000.0, ExtraStore.Empty), 0.0)
    }

    // --- Transitions ---

    @Test
    fun firstValuesGrowFromTheBaseline() {
        val transition = ValueTransition()
        transition.setTarget(arrayOf(floatArrayOf(1f, Float.NaN, 0.5f)), fraction = 1f, baseline = 0.2f)

        assertArrayEquals(floatArrayOf(0.2f, Float.NaN, 0.2f), transition.values(0f)[0], 1e-6f)
        assertArrayEquals(floatArrayOf(0.6f, Float.NaN, 0.35f), transition.values(0.5f)[0], 1e-6f)
        assertArrayEquals(floatArrayOf(1f, Float.NaN, 0.5f), transition.values(1f)[0], 1e-6f)
    }

    @Test
    fun interruptedTransitionContinuesFromWhatIsShown() {
        val transition = ValueTransition()
        transition.setTarget(arrayOf(floatArrayOf(1f)), fraction = 1f, baseline = 0f)
        // Halfway to 1, a new target arrives.
        transition.setTarget(arrayOf(floatArrayOf(0f, 0.8f)), fraction = 0.5f, baseline = 0f)

        assertArrayEquals(floatArrayOf(0.5f, 0f), transition.values(0f)[0], 1e-6f)
        assertArrayEquals(floatArrayOf(0f, 0.8f), transition.values(1f)[0], 1e-6f)
    }

    @Test
    fun framesReuseTheSameBuffer() {
        val transition = ValueTransition()
        transition.setTarget(arrayOf(floatArrayOf(1f)), 1f, 0f)

        assertSame(transition.values(0.3f), transition.values(0.7f))
    }

    // --- Producer and models ---

    @Test
    fun producerBuildsLayerModelsWithExtras() = runBlocking {
        val producer = CartesianChartModelProducer()
        val labels = ExtraStore.Key<List<String>>()

        producer.runTransaction {
            lineModel { series(listOf(1, null, 3)) }
            columnModel { series(4, 5) }
            extras { it[labels] = listOf("a", "b", "c") }
        }

        val model = producer.model.value!!
        assertEquals(3, model.xCount)
        assertTrue((model.models[0] as LineCartesianLayerModel).series[0][1].isNaN())
        assertEquals(ColumnCartesianLayerModel.build { series(4, 5) }, model.models[1])
        assertEquals(listOf("a", "b", "c"), model.extraStore[labels])
    }

    @Test
    fun equalDataIsTheSameModel() = runBlocking {
        val producer = CartesianChartModelProducer()
        producer.runTransaction { lineModel { series(1, 2) } }
        val first = producer.model.value

        producer.runTransaction { lineModel { series(1, 2) } }

        // Equal models are deduplicated, so hosts do not re-animate.
        assertSame(first, producer.model.value)
    }

    // --- Pie ---

    @Test
    fun pieFractionsIgnoreNegativeValues() {
        val model = PieChartModel(floatArrayOf(3f, 1f, -2f))

        assertArrayEquals(floatArrayOf(0.75f, 0.25f, 0f), model.fractions, 1e-6f)
    }

    @Test
    fun pieHitTestFindsTheSliceUnderTheFinger() {
        val fractions = floatArrayOf(0.5f, 0.25f, 0.25f)
        // Starting at 12 o'clock and going clockwise: right half, bottom-left quarter, top-left quarter.
        assertEquals(0, pieSliceAt(dx = 80f, dy = 0f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions))
        assertEquals(1, pieSliceAt(dx = -60f, dy = 60f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions))
        assertEquals(2, pieSliceAt(dx = -60f, dy = -60f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions))
        // The hole and outside the ring select nothing.
        assertEquals(-1, pieSliceAt(dx = 10f, dy = 10f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions))
        assertEquals(-1, pieSliceAt(dx = 150f, dy = 0f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions))
    }

    @Test
    fun extraStoreEqualityFollowsContents() {
        val key = ExtraStore.Key<String>()
        val store = com.usesecuro.core.charts.common.data.MutableExtraStore().apply { this[key] = "x" }

        assertEquals("x", store[key])
        assertNull(ExtraStore.Empty.getOrNull(key))
    }

    // --- Bands ---

    @Test
    fun bandsFillOnlyWhereBothEdgesHaveAValue() {
        val nan = Float.NaN
        val lower = floatArrayOf(1f, 2f, nan, 4f, 5f, 6f, nan, 8f)
        val upper = floatArrayOf(3f, 4f, 5f, 6f, nan, 9f, 9f, 9f)

        // Index 2 lacks its lower edge and 4 its upper; 3, 5 and 7 stand alone: no width to fill.
        assertEquals(listOf(0..1), bandSegments(lower, upper))
        assertEquals(listOf(0..2), bandSegments(floatArrayOf(1f, 1f, 1f), floatArrayOf(2f, 2f, 2f)))
        assertTrue(bandSegments(floatArrayOf(nan, nan), floatArrayOf(1f, 1f)).isEmpty())
    }

    @Test
    fun bandModelsKeepBothEdgesAndCompareByContent() = runBlocking {
        val model = RangeCartesianLayerModel.build { band(listOf(1, null, 3), listOf(4, 5, 6)) }
        assertEquals(2, model.series.size)
        assertTrue(model.series[0][1].isNaN())
        assertEquals(3, model.xCount)
        assertEquals(model, RangeCartesianLayerModel.build { band(listOf(1, null, 3), listOf(4, 5, 6)) })

        val producer = CartesianChartModelProducer()
        producer.runTransaction {
            rangeModel { band(listOf(-1, 0), listOf(2, 3)) }
            lineModel { series(0, 1) }
        }
        val built = producer.model.value!!
        assertTrue(built.models[0] is RangeCartesianLayerModel)
        assertTrue(built.models[1] is LineCartesianLayerModel)
    }
}
