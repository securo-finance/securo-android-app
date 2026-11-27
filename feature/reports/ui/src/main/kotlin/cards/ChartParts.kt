package com.usesecuro.feature.reports.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.layer.LineCartesianLayer
import com.usesecuro.core.charts.cartesian.marker.DefaultCartesianMarker
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.rememberAxisLabelComponent
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.format

/** Exact amounts per series and point, for the marker (geometry uses floats). */
internal val AmountsKey = ExtraStore.Key<List<List<Money?>>>()

/** One label per point, for the bottom axis and the marker. */
internal val LabelsKey = ExtraStore.Key<List<String>>()

/** The outlined card every report section sits in, with its title. */
@Composable
internal fun ReportCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val dims = MaterialTheme.dims
    // Filled like every summary and chart card (the Dashboard's); outlines are for list items.
    SecuroCard(Modifier.contentWidth().padding(horizontal = dims.spacing.l)) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

/** Compact amounts (`R$1.2K`) on about [count] round values; no labels while amounts are hidden. */
@Composable
internal fun rememberAmountAxis(
    currency: CurrencyCode,
    count: Int = 4,
    labelAlignment: VerticalAxis.LabelAlignment = VerticalAxis.LabelAlignment.End,
): VerticalAxis {
    val locale = LocalLocale.current.platformLocale
    val label = rememberAxisLabelComponent()
    return VerticalAxis.rememberStart(
        label = label.takeUnless { LocalHideAmounts.current },
        valueFormatter = remember(currency, locale) {
            val format = compactAmountFormat(currency, locale)
            CartesianValueFormatter { _, value -> format(value) }
        },
        itemPlacer = remember(count) { VerticalAxis.ItemPlacer.count(count) },
        labelAlignment = labelAlignment,
    )
}

/** The period labels from [LabelsKey]. */
@Composable
internal fun rememberPeriodAxis(): HorizontalAxis = HorizontalAxis.rememberBottom(
    valueFormatter = remember {
        CartesianValueFormatter { context, value ->
            context.extraStore[LabelsKey].getOrElse(
                value.toInt()
            ) { "" }
        }
    },
)

/** A smooth line: solid with a fading area under it ([areaAlpha]), or dashed without one. */
internal fun smoothLine(
    color: Color,
    thickness: Dp,
    dashed: Boolean = false,
    areaAlpha: Float? = null
) = LineCartesianLayer.Line(
    fill = LineCartesianLayer.LineFill.single(Fill(color)),
    stroke = if (dashed) LineCartesianLayer.LineStroke.Dashed(thickness = thickness) else LineCartesianLayer.LineStroke.Continuous(
        thickness
    ),
    areaFill = areaAlpha?.let {
        LineCartesianLayer.AreaFill.single(
            Fill.verticalGradient(
                color.copy(
                    alpha = it
                ), color.copy(alpha = 0f)
            )
        )
    },
    interpolator = LineCartesianLayer.Interpolator.cubic(),
)

/** The point's label, then each series' exact amount (from [AmountsKey]) in its color. */
@Composable
internal fun rememberMarkerFormatter(colors: List<Color>): DefaultCartesianMarker.ValueFormatter {
    val neutral = MaterialTheme.colorScheme.onSurface
    val hideAmounts = LocalHideAmounts.current
    val locale = LocalLocale.current.platformLocale
    return remember(colors, hideAmounts, locale, neutral) {
        DefaultCartesianMarker.ValueFormatter { context, target ->
            val amounts = context.extraStore[AmountsKey]
            buildAnnotatedString {
                append(context.extraStore[LabelsKey].getOrElse(target.index) { "" })
                amounts.forEachIndexed { series, values ->
                    val money = values.getOrNull(target.index) ?: return@forEachIndexed
                    append("  ")
                    withStyle(
                        SpanStyle(
                            color = colors.getOrElse(series) { neutral },
                            fontWeight = FontWeight.SemiBold
                        )
                    ) {
                        append(if (hideAmounts) MASKED_AMOUNT else money.format(locale))
                    }
                }
            }
        }
    }
}
