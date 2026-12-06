package com.usesecuro.feature.payees.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.usesecuro.core.designsystem.component.ShimmerContainer
import com.usesecuro.core.designsystem.component.loadingSemantics
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims

/**
 * The totals card's figures while they load, laid out like [SummaryLines]: two amounts with their
 * labels, the divider, then the count, the last date and the top category. Every bar is as tall as
 * the text line it stands for, so the card keeps its height when the figures fade in.
 */
@Composable
internal fun TotalsSkeleton(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val skeleton = dims.skeleton
    val type = MaterialTheme.typography
    ShimmerContainer(modifier.loadingSemantics()) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.sPlus)) {
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                repeat(TOTALS_FIGURES) {
                    Column(Modifier.weight(1f)) {
                        TextBone(skeleton.titleWidth, type.labelMedium)
                        TextBone(skeleton.shortLineWidth, type.titleLarge)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            repeat(TOTALS_LINES) {
                Row(Modifier.fillMaxWidth()) {
                    TextBone(skeleton.shortLineWidth, type.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    TextBone(skeleton.titleWidth, type.bodyMedium)
                }
            }
        }
    }
}

/** Recent transactions while they load: rows shaped like [TransactionRow] (avatar, two lines, amount). */
@Composable
internal fun RecentSkeleton(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val skeleton = dims.skeleton
    val type = MaterialTheme.typography
    ShimmerContainer(modifier.loadingSemantics()) {
        // Spaced like the list's own rows, which are separate items of the page.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            repeat(RECENT_ROWS) {
                Row(
                    Modifier.contentWidth().padding(vertical = dims.spacing.xsPlus),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    ShimmerBlock(Modifier.size(dims.avatar.medium), CircleShape)
                    Column(Modifier.weight(1f)) {
                        TextBone(skeleton.shortLineWidth, type.bodyLarge)
                        TextBone(skeleton.headlineWidth, type.bodySmall)
                    }
                    TextBone(skeleton.amountWidth, type.titleSmall, Alignment.CenterEnd)
                }
            }
        }
    }
}

/** A line of text in [style]: as tall as the real line, with a bar the size of its letters. */
@Composable
private fun TextBone(width: Dp, style: TextStyle, alignment: Alignment = Alignment.CenterStart) {
    val density = LocalDensity.current
    val line = with(density) { style.lineHeight.toDp() }
    val bar = with(density) { style.fontSize.toDp() } * LETTER_HEIGHT
    Box(Modifier.width(width).height(line), contentAlignment = alignment) {
        ShimmerBlock(Modifier.fillMaxWidth().height(bar))
    }
}

/** Spent and received. */
private const val TOTALS_FIGURES = 2

/** The transaction count, the last date and the most used category. */
private const val TOTALS_LINES = 3

/** About as many as a payee's page shows above the fold. */
private const val RECENT_ROWS = 3

/** A text bar's height against the font size: about the height of its letters, not the whole line. */
private const val LETTER_HEIGHT = 0.7f

@PreviewLightDark
@Composable
private fun PayeeDetailSkeletonsPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l),
            ) {
                TotalsSkeleton()
                RecentSkeleton()
            }
        }
    }
}
