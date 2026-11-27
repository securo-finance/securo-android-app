package com.usesecuro.core.charts

import androidx.compose.ui.geometry.Rect
import com.usesecuro.core.charts.cartesian.CartesianDrawingContext
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.data.LineCartesianLayerModel
import com.usesecuro.core.charts.cartesian.horizontalLayerBounds
import com.usesecuro.core.charts.pie.pieSliceAt
import org.junit.Assert.assertEquals
import org.junit.Test

/** Right-to-left layouts: the x axis runs from the right, the value axis sits on the right. */
class RtlChartsTest {

    private fun context(rtl: Boolean, segments: Boolean, points: Int) = CartesianDrawingContext().apply {
        model = CartesianChartModel(
            if (segments) {
                ColumnCartesianLayerModel.build { series(List(points) { it + 1 }) }
            } else {
                LineCartesianLayerModel.build { series(List(points) { it + 1 }) }
            },
        )
        layerBounds = Rect(left = 40f, top = 0f, right = 140f, bottom = 50f)
        usesSegments = segments
        isRtl = rtl
    }

    @Test
    fun linesStartAtTheRightEdgeInRtl() {
        val ltr = context(rtl = false, segments = false, points = 5)
        val rtl = context(rtl = true, segments = false, points = 5)

        assertEquals(40f, ltr.xAt(0), 0f)
        assertEquals(140f, ltr.xAt(4), 0f)
        assertEquals(140f, rtl.xAt(0), 0f)
        assertEquals(40f, rtl.xAt(4), 0f)
        assertEquals(115f, rtl.xAt(1), 0f)
    }

    @Test
    fun columnsSitInMirroredSlots() {
        val rtl = context(rtl = true, segments = true, points = 4)

        // Slots of 25 from the right: centers at 127.5, 102.5, 77.5, 52.5.
        assertEquals(127.5f, rtl.xAt(0), 0f)
        assertEquals(52.5f, rtl.xAt(3), 0f)
    }

    @Test
    fun aSinglePointStaysCentered() {
        assertEquals(90f, context(rtl = true, segments = false, points = 1).xAt(0), 0f)
    }

    @Test
    fun theMarkerFindsTheIndexUnderTheFingerInRtl() {
        val line = context(rtl = true, segments = false, points = 5)
        val columns = context(rtl = true, segments = true, points = 4)

        assertEquals(0, line.indexAt(138f))
        assertEquals(4, line.indexAt(42f))
        assertEquals(1, line.indexAt(115f))
        assertEquals(0, columns.indexAt(139f))
        assertEquals(3, columns.indexAt(41f))
        // Every drawn x maps back to its own index.
        for (i in 0 until 4) assertEquals(i, columns.indexAt(columns.xAt(i)))
    }

    @Test
    fun theValueAxisTakesTheRightSideInRtl() {
        assertEquals(30f to 196f, horizontalLayerBounds(width = 200f, axisRoom = 30f, edge = 4f, rtl = false, xLabelWidths = null))
        assertEquals(4f to 170f, horizontalLayerBounds(width = 200f, axisRoom = 30f, edge = 4f, rtl = true, xLabelWidths = null))
    }

    @Test
    fun edgeLabelsStayOnScreenOnTheirOwnSide() {
        // The first label (20 wide) is at the right in RTL, the last one (60 wide) at the left.
        val rtl = horizontalLayerBounds(width = 200f, axisRoom = 10f, edge = 4f, rtl = true, xLabelWidths = listOf(20f, 30f, 60f))
        val ltr = horizontalLayerBounds(width = 200f, axisRoom = 10f, edge = 4f, rtl = false, xLabelWidths = listOf(20f, 30f, 60f))

        assertEquals(30f to 190f, rtl)
        assertEquals(10f to 170f, ltr)
    }

    @Test
    fun aMirroredPieRunsCounterclockwise() {
        val fractions = floatArrayOf(0.5f, 0.25f, 0.25f)

        // The first half is on the left when mirrored, the quarters on the right.
        assertEquals(0, pieSliceAt(dx = -80f, dy = 0f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions, mirrored = true))
        assertEquals(1, pieSliceAt(dx = 60f, dy = 60f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions, mirrored = true))
        assertEquals(2, pieSliceAt(dx = 60f, dy = -60f, innerRadius = 50f, outerRadius = 100f, rotation = -90f, fractions = fractions, mirrored = true))
    }
}
