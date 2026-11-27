package com.usesecuro.core.charts.cartesian.axis

import com.usesecuro.core.charts.cartesian.data.MIN_TICKS
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.common.component.LineComponent
import com.usesecuro.core.charts.common.component.TextComponent
import com.usesecuro.core.charts.common.component.rememberAxisGuidelineComponent
import com.usesecuro.core.charts.common.component.rememberAxisLabelComponent
import com.usesecuro.core.charts.common.component.rememberAxisLineComponent

/**
 * The value axis at the start of the chart. Its labels sit on "nice" values (1, 2, 2.5, 5 × 10ⁿ)
 * and the y range is widened to them, so gridlines always line up with round numbers.
 * Mirrors Vico's `VerticalAxis`.
 */
class VerticalAxis internal constructor(
    val label: TextComponent?,
    val valueFormatter: CartesianValueFormatter,
    val guideline: LineComponent?,
    val line: LineComponent?,
    val itemPlacer: ItemPlacer,
    val labelAlignment: LabelAlignment = LabelAlignment.End,
) {
    /** Where labels of different widths line up: at the chart's start edge, or against the plot. */
    enum class LabelAlignment { Start, End }

    /** How many labels to aim for; the exact number depends on where the round values fall. */
    class ItemPlacer private constructor(internal val count: Int) {
        companion object {
            fun count(count: Int = 5): ItemPlacer = ItemPlacer(count.coerceAtLeast(MIN_TICKS))
        }
    }

    companion object
}

/**
 * The x axis at the bottom. Labels that would overlap are skipped automatically unless
 * [ItemPlacer.aligned] gets a fixed spacing. Mirrors Vico's `HorizontalAxis`.
 */
class HorizontalAxis internal constructor(
    val label: TextComponent?,
    val valueFormatter: CartesianValueFormatter,
    val guideline: LineComponent?,
    val line: LineComponent?,
    val itemPlacer: ItemPlacer,
) {
    /** Labels every [spacing] x values (`null` = as dense as fits), starting at [offset]. */
    class ItemPlacer private constructor(internal val spacing: Int?, internal val offset: Int) {
        companion object {
            fun aligned(spacing: Int? = null, offset: Int = 0): ItemPlacer = ItemPlacer(spacing?.coerceAtLeast(1), offset.coerceAtLeast(0))
        }
    }

    companion object
}

@Composable
fun VerticalAxis.Companion.rememberStart(
    label: TextComponent? = rememberAxisLabelComponent(),
    valueFormatter: CartesianValueFormatter = remember { CartesianValueFormatter.decimal() },
    guideline: LineComponent? = rememberAxisGuidelineComponent(),
    line: LineComponent? = null,
    itemPlacer: VerticalAxis.ItemPlacer = remember { VerticalAxis.ItemPlacer.count() },
    labelAlignment: VerticalAxis.LabelAlignment = VerticalAxis.LabelAlignment.End,
): VerticalAxis = remember(label, valueFormatter, guideline, line, itemPlacer, labelAlignment) {
    VerticalAxis(label, valueFormatter, guideline, line, itemPlacer, labelAlignment)
}

@Composable
fun HorizontalAxis.Companion.rememberBottom(
    label: TextComponent? = rememberAxisLabelComponent(),
    valueFormatter: CartesianValueFormatter = remember { CartesianValueFormatter.decimal() },
    guideline: LineComponent? = null,
    line: LineComponent? = rememberAxisLineComponent(),
    itemPlacer: HorizontalAxis.ItemPlacer = remember { HorizontalAxis.ItemPlacer.aligned() },
): HorizontalAxis = remember(label, valueFormatter, guideline, line, itemPlacer) {
    HorizontalAxis(label, valueFormatter, guideline, line, itemPlacer)
}

/** Space between an axis and its labels. */
internal val AxisLabelGap: Dp = 2.dp
