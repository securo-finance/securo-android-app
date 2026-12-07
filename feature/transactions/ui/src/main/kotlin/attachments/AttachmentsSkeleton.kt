package com.usesecuro.feature.transactions.ui.attachments

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.component.ShimmerContainer
import com.usesecuro.core.designsystem.component.ShimmerTextLine
import com.usesecuro.core.designsystem.component.loadingSemantics
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

/**
 * Attachments while Securo lists them, shaped like the answer: [expected] file cards (the count the
 * cached transaction carries) and the add slot after them, or the wide "Add a file" tile when the
 * transaction has none. Same sizes and gaps as the loaded grid, so the form below doesn't move when
 * the files arrive. Like every skeleton, it only shows when the answer takes over 300 ms.
 */
@Composable
internal fun AttachmentsSkeleton(expected: Int, maxPerTransaction: Int, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    if (expected <= 0) {
        val tile = Modifier.fillMaxWidth().height(dims.component.attachmentAddTileHeight)
        ShimmerContainer(
            modifier.fillMaxWidth().loadingSemantics(),
            chrome = { AddOutline(tile) },
        ) {
            AddSlotShapes(tile)
        }
        return
    }
    val files = expected.coerceAtMost(maxPerTransaction)
    val slots = files + if (files < maxPerTransaction) 1 else 0
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = dims.spacing.m
        val cardWidth = (maxWidth - gap) / 2
        ShimmerContainer(
            Modifier.loadingSemantics(),
            // The cards' own surfaces stay still under the shapes, like a loaded card's.
            chrome = {
                SlotGrid(slots, cardWidth, gap) { slot ->
                    if (slot < files) CardSurface(cardWidth) else AddOutline(cardSize(cardWidth))
                }
            },
        ) {
            SlotGrid(slots, cardWidth, gap) { slot ->
                if (slot < files) FileCardShapes(cardWidth) else AddSlotShapes(cardSize(cardWidth))
            }
        }
    }
}

@Composable
private fun SlotGrid(slots: Int, cardWidth: Dp, gap: Dp, slot: @Composable (Int) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        repeat(slots) { index -> Box(Modifier.width(cardWidth)) { slot(index) } }
    }
}

@Composable
private fun CardSurface(width: Dp) {
    Box(
        Modifier.width(width)
            .height(MaterialTheme.dims.component.attachmentCardHeight)
            .background(MaterialTheme.colorScheme.surfaceContainer, CardDefaults.shape)
    )
}

/** A loaded card's type area on top, then its name and "size · date" lines. */
@Composable
private fun FileCardShapes(width: Dp) {
    val dims = MaterialTheme.dims
    val typography = MaterialTheme.typography
    val corner = CardDefaults.shape
    Column(Modifier.width(width).height(dims.component.attachmentCardHeight)) {
        ShimmerBlock(
            Modifier.fillMaxWidth().weight(1f),
            if (corner is RoundedCornerShape) {
                corner.copy(bottomStart = ZERO_CORNER, bottomEnd = ZERO_CORNER)
            } else {
                corner
            },
        )
        Column(Modifier.padding(horizontal = dims.spacing.sPlus, vertical = dims.spacing.s)) {
            ShimmerTextLine(dims.skeleton.shortLineWidth.coerceAtMost(width), typography.labelLarge)
            ShimmerTextLine(dims.skeleton.titleWidth, typography.labelSmall)
        }
    }
}

/** The add tile's still outline, like the loaded one's border. */
@Composable
private fun AddOutline(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Box(
        modifier.border(
            dims.border.thin,
            MaterialTheme.colorScheme.outlineVariant,
            RoundedCornerShape(dims.corner.mediumLarge),
        )
    )
}

/** The add tile's "+" and its label and rules lines, centered like the loaded tile's. */
@Composable
private fun AddSlotShapes(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val typography = MaterialTheme.typography
    Column(
        modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShimmerBlock(Modifier.size(dims.icon.large), CircleShape)
        ShimmerTextLine(dims.skeleton.shortLineWidth, typography.labelLarge)
        ShimmerTextLine(dims.skeleton.titleWidth, typography.labelSmall)
    }
}

@Composable
private fun cardSize(width: Dp): Modifier =
    Modifier.width(width).height(MaterialTheme.dims.component.attachmentCardHeight)

private val ZERO_CORNER = CornerSize(0)

@PreviewLightDark
@Composable
private fun AttachmentsSkeletonPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l),
            ) {
                AttachmentsSkeleton(expected = 0, maxPerTransaction = PREVIEW_MAX)
                AttachmentsSkeleton(expected = 2, maxPerTransaction = PREVIEW_MAX)
            }
        }
    }
}

private const val PREVIEW_MAX = 10
