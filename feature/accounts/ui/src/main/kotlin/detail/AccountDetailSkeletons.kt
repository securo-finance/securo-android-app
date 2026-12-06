package com.usesecuro.feature.accounts.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.component.ShimmerContainer
import com.usesecuro.core.designsystem.component.ShimmerTextLine
import com.usesecuro.core.designsystem.component.loadingSemantics
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

/**
 * "This month" while it loads: an income and an expenses line, label at the start and amount at the
 * end, as tall as the real lines, so the card keeps its height when the figures fade in.
 */
@Composable
internal fun SummarySkeleton(modifier: Modifier = Modifier) {
    val skeleton = MaterialTheme.dims.skeleton
    FactLinesSkeleton(SUMMARY_LINES, skeleton.titleWidth, modifier)
}

/** A credit card's bills while they load: a due date and its total, like a line of the loaded list. */
@Composable
internal fun BillsSkeleton(modifier: Modifier = Modifier) {
    val skeleton = MaterialTheme.dims.skeleton
    FactLinesSkeleton(BILL_LINES, skeleton.shortLineWidth, modifier)
}

@Composable
private fun FactLinesSkeleton(lines: Int, labelWidth: Dp, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val style = MaterialTheme.typography.bodyMedium
    ShimmerContainer(modifier.loadingSemantics()) {
        // Spaced like DetailCard's own lines.
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            repeat(lines) {
                Row(Modifier.fillMaxWidth()) {
                    ShimmerTextLine(labelWidth, style)
                    Spacer(Modifier.weight(1f))
                    ShimmerTextLine(dims.skeleton.amountWidth, style, alignment = Alignment.CenterEnd)
                }
            }
        }
    }
}

/** Income and expenses, always shown; the expected figures join only when they differ. */
private const val SUMMARY_LINES = 2

/**
 * One line: the exact height of "No bills yet" and of a single bill. How many bills a card has is
 * unknown until the answer arrives, so a longer list grows downward from a line already in place.
 */
private const val BILL_LINES = 1

@PreviewLightDark
@Composable
private fun AccountDetailSkeletonsPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l),
            ) {
                DetailCard(title = "This month") { SummarySkeleton() }
                DetailCard(title = "Bills") { BillsSkeleton() }
            }
        }
    }
}
