package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.dims

/**
 * Wide windows' loading state for a grid of [TileCard]s: [headers] cards across the width, then
 * [sections], each a heading (unless the grid has none: [headings]) over [rows] rows of tiles,
 * as many to a row as the grid fits
 * (`GridCells.Adaptive(tileMinWidth)`), [heightRatio] × their width tall like [atLeastSquare].
 * Give it the grid's side padding; it fills the width it gets.
 */
@Composable
fun ShimmerTiles(
    modifier: Modifier = Modifier,
    headers: List<Dp> = emptyList(),
    sections: Int = 1,
    rows: Int = 2,
    heightRatio: Float = 1f,
    headings: Boolean = true,
) {
    val dims = MaterialTheme.dims
    val gap = dims.spacing.m
    ShimmerContainer(modifier.loadingSemantics()) {
        BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds()) {
            val columns = ((maxWidth + gap) / (dims.layout.tileMinWidth + gap)).toInt().coerceAtLeast(1)
            // As tall as its tiles, past the bottom of the window if need be (cut off there), so they keep their shape.
            Column(
                Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                headers.forEach { height ->
                    ShimmerBlock(Modifier.fillMaxWidth().height(height), RoundedCornerShape(dims.corner.largePlus))
                }
                repeat(sections) {
                    // A section's heading, like the grids' full-line headings.
                    if (headings) {
                        ShimmerBlock(
                            Modifier.padding(top = dims.spacing.s).width(dims.skeleton.shortLineWidth).height(dims.skeleton.textLine),
                        )
                    }
                    repeat(rows) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            repeat(columns) {
                                ShimmerBlock(Modifier.weight(1f).atLeastSquare(heightRatio), MaterialTheme.shapes.medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Wide windows' loading state for cards in columns side by side (the Dashboard's two columns,
 * Budgets under their summary): [headers] cards across the width, then one column of card blocks
 * per entry of [columns], equally wide.
 */
@Composable
fun ShimmerColumns(columns: List<List<Dp>>, modifier: Modifier = Modifier, headers: List<Dp> = emptyList()) {
    val dims = MaterialTheme.dims
    val shape = RoundedCornerShape(dims.corner.largePlus)
    ShimmerContainer(modifier.loadingSemantics()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
            headers.forEach { height -> ShimmerBlock(Modifier.fillMaxWidth().height(height), shape) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dims.spacing.l), verticalAlignment = Alignment.Top) {
                columns.forEach { heights ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                        heights.forEach { height -> ShimmerBlock(Modifier.fillMaxWidth().height(height), shape) }
                    }
                }
            }
        }
    }
}

/**
 * A list's loading state shaped like the list: [ShimmerList]'s rows, or [ShimmerTiles] (with a
 * grid's padding) where the content is at least `twoColumnMinWidth` wide and lists show as tiles.
 */
@Composable
fun ShimmerListOrTiles(modifier: Modifier = Modifier, heightRatio: Float = 1f, sections: Int = 1, headings: Boolean = true) {
    val dims = MaterialTheme.dims
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            ShimmerTiles(
                Modifier.padding(start = dims.spacing.l, top = dims.spacing.s, end = dims.spacing.l),
                sections = sections,
                heightRatio = heightRatio,
                headings = headings,
            )
        } else {
            ShimmerList()
        }
    }
}
