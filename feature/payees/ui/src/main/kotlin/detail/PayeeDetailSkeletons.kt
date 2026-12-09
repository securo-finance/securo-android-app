package com.usesecuro.feature.payees.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.component.ShimmerTextLine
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
                        ShimmerTextLine(skeleton.titleWidth, type.labelMedium)
                        ShimmerTextLine(skeleton.shortLineWidth, type.titleLarge)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            repeat(TOTALS_LINES) {
                Row(Modifier.fillMaxWidth()) {
                    ShimmerTextLine(skeleton.shortLineWidth, type.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    ShimmerTextLine(skeleton.titleWidth, type.bodyMedium)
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
                        ShimmerTextLine(skeleton.shortLineWidth, type.bodyLarge)
                        ShimmerTextLine(skeleton.headlineWidth, type.bodySmall)
                    }
                    ShimmerTextLine(skeleton.amountWidth, type.titleSmall, alignment = Alignment.CenterEnd)
                }
            }
        }
    }
}

/** Spent and received. */
private const val TOTALS_FIGURES = 2

/** The transaction count, the last date and the most used category. */
private const val TOTALS_LINES = 3

/** About as many as a payee's page shows above the fold. */
private const val RECENT_ROWS = 3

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
