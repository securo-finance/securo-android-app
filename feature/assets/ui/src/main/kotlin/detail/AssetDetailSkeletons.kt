package com.usesecuro.feature.assets.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.ShimmerContainer
import com.usesecuro.core.designsystem.component.loadingSemantics
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims

/**
 * A holding's buys and sells while they load, laid out like its `TradeRow`s: the kind badge and the
 * detail, the date under them, the total at the end and the divider. Every bar is as tall as the
 * line it stands for and the rows sit as far apart as the list's items, so nothing moves when the
 * trades fade in.
 */
@Composable
internal fun LedgerSkeleton(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val skeleton = dims.skeleton
    val type = MaterialTheme.typography
    ShimmerContainer(modifier.loadingSemantics()) {
        // The real rows are separate list items, spaced like the rest of the detail's list.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            repeat(LEDGER_ROWS) {
                Column(Modifier.contentWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // The kind badge: a pill as tall as the badge itself.
                                ShimmerBlock(
                                    Modifier.width(skeleton.amountWidth)
                                        .height(lineHeight(type.labelSmall) + dims.spacing.hairline * 2),
                                    CircleShape,
                                )
                                TextBone(skeleton.shortLineWidth, type.bodySmall)
                            }
                            TextBone(skeleton.titleWidth, type.labelSmall)
                        }
                        TextBone(skeleton.amountWidth, type.titleSmall, Alignment.CenterEnd)
                    }
                    HorizontalDivider(
                        Modifier.padding(start = dims.spacing.l),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

/**
 * The value chart's card body while the ledger loads, laid out like `ValueChartCard`: the title, the
 * plot at the chart's own height and the buy/sell legend, so the sections under it stay put.
 */
@Composable
internal fun ChartSkeleton(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val skeleton = dims.skeleton
    val type = MaterialTheme.typography
    ShimmerContainer(modifier.loadingSemantics()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            TextBone(skeleton.headlineWidth, type.titleMedium)
            ShimmerBlock(Modifier.fillMaxWidth().height(dims.chart.heightMedium))
            TextBone(skeleton.shortLineWidth, type.labelMedium)
        }
    }
}

/** A line of text in [style]: as tall as the real line, with a bar the size of its letters. */
@Composable
private fun TextBone(width: Dp, style: TextStyle, alignment: Alignment = Alignment.CenterStart) {
    val bar = with(LocalDensity.current) { style.fontSize.toDp() } * LETTER_HEIGHT
    Box(Modifier.width(width).height(lineHeight(style)), contentAlignment = alignment) {
        ShimmerBlock(Modifier.fillMaxWidth().height(bar))
    }
}

@Composable
private fun lineHeight(style: TextStyle): Dp = with(LocalDensity.current) { style.lineHeight.toDp() }

/** About as many as fit under a holding's chart above the fold. */
private const val LEDGER_ROWS = 3

/** A text bar's height against the font size: about the height of its letters, not the whole line. */
private const val LETTER_HEIGHT = 0.7f

@PreviewLightDark
@Composable
private fun AssetDetailSkeletonsPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
                SecuroCard(Modifier.contentWidth().padding(horizontal = MaterialTheme.dims.spacing.l)) { ChartSkeleton() }
                LedgerSkeleton()
            }
        }
    }
}
