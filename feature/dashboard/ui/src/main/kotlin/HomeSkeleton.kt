package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.component.ShimmerBlock
import com.usesecuro.core.designsystem.component.ShimmerContainer
import com.usesecuro.core.designsystem.component.loadingSemantics
import com.usesecuro.core.designsystem.component.shimmerTheme
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims

/**
 * Home while a month loads, in the shape of what comes: the "Updated" line, the Summary card, the
 * row of round shortcuts and the spending card with its donut. Each card keeps its surface and only
 * the text and chart shapes shimmer, so when the data lands every piece is already where it will
 * be (no jump), and the eye has started reading the page before it fills in.
 */
@Composable
internal fun HomeSkeleton(modifier: Modifier = Modifier) {
    ShimmerContainer(
        modifier.loadingSemantics(),
        chrome = { HomeSkeletonLayer(bones = false) },
    ) { HomeSkeletonLayer(bones = true) }
}

/**
 * One layer of the skeleton: the shapes ([bones]) or the card surfaces under them. Both layers
 * lay out the same way, so they line up exactly.
 */
@Composable
private fun HomeSkeletonLayer(bones: Boolean) {
    val dims = MaterialTheme.dims
    val skeleton = dims.skeleton
    val type = MaterialTheme.typography
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        Box(Modifier.contentWidth()) { TextBone(bones, skeleton.shortLineWidth, type.labelMedium) }
        SkeletonCard(bones) {
            TextBone(bones, skeleton.titleWidth, type.titleMedium)
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                    TextBone(bones, skeleton.titleWidth, type.labelLarge)
                    TextBone(bones, skeleton.headlineWidth, type.headlineSmall)
                    TextBone(bones, skeleton.amountWidth, type.bodySmall)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                    TextBone(bones, skeleton.shortLineWidth, type.labelLarge, Alignment.CenterEnd)
                    TextBone(bones, skeleton.amountWidth, type.headlineSmall, Alignment.CenterEnd)
                }
            }
        }
        ShortcutsBones(bones)
        SkeletonCard(bones) {
            TextBone(bones, skeleton.headlineWidth, type.titleMedium)
            Box(Modifier.fillMaxWidth(), Alignment.Center) { DonutBone(bones) }
        }
    }
}

/** The shortcuts' row: four round buttons over their labels, with the same padding as the real ones. */
@Composable
private fun ShortcutsBones(bones: Boolean) {
    val dims = MaterialTheme.dims
    Row(Modifier.contentWidth(), horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        repeat(HOME_SHORTCUTS) {
            Column(
                Modifier.weight(1f).padding(horizontal = dims.spacing.xs, vertical = dims.spacing.s),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
            ) {
                Bone(bones, Modifier.size(dims.layout.minTouchTarget), CircleShape)
                TextBone(bones, dims.skeleton.amountWidth, MaterialTheme.typography.labelMedium, Alignment.Center)
            }
        }
    }
}

/** A dashboard card's surface (in the chrome layer) with its padding and spacing. */
@Composable
private fun SkeletonCard(bones: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val dims = MaterialTheme.dims
    val surface = if (bones) Modifier else Modifier.background(MaterialTheme.colorScheme.surface, CardDefaults.shape)
    Column(
        Modifier.contentWidth().then(surface).padding(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        content = content,
    )
}

/** A line of text in [style]: as tall as the real line, with a bar the size of its letters. */
@Composable
private fun TextBone(bones: Boolean, width: Dp, style: TextStyle, alignment: Alignment = Alignment.CenterStart) {
    val density = LocalDensity.current
    val line = with(density) { style.lineHeight.toDp() }
    val bar = with(density) { style.fontSize.toDp() } * LETTER_HEIGHT
    Box(Modifier.width(width).height(line), contentAlignment = alignment) {
        Bone(bones, Modifier.fillMaxWidth().height(bar))
    }
}

/** The spending donut's ring, as thick as the real one (its size less the label in its hole). */
@Composable
private fun DonutBone(bones: Boolean) {
    val chart = MaterialTheme.dims.chart
    val ring = Modifier.size(chart.donutMedium)
    if (bones) {
        Box(ring.border((chart.donutMedium - chart.centerLabel) / 2, shimmerTheme().backgroundColor, CircleShape))
    } else {
        Spacer(ring)
    }
}

@Composable
private fun Bone(
    bones: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MaterialTheme.dims.corner.extraSmall),
) {
    if (bones) ShimmerBlock(modifier, shape) else Spacer(modifier)
}

/** Expense, income, transfer and search, as [HomeShortcuts] shows them. */
private const val HOME_SHORTCUTS = 4

/** A text bar's height against the font size: about the height of its letters, not the whole line. */
private const val LETTER_HEIGHT = 0.7f

@PreviewLightDark
@Composable
private fun HomeSkeletonPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeSkeleton(Modifier.padding(MaterialTheme.dims.spacing.l))
        }
    }
}
