package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

@PreviewLightDark
@Composable
private fun ShimmerContainerPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ShimmerSurface(isLoading = true) {
                ShimmerContainer(Modifier.padding(dims.spacing.l)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                        ShimmerBlock(Modifier.size(dims.avatar.large), CircleShape)
                        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)) {
                            ShimmerBlock(Modifier.width(dims.skeleton.lineWidth).height(dims.skeleton.textLine))
                            ShimmerBlock(Modifier.width(dims.skeleton.shortLineWidth).height(dims.skeleton.captionLine))
                        }
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ShimmerSurfaceStoppedPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ShimmerSurface(isLoading = false) {
                ShimmerContainer(Modifier.padding(dims.spacing.l)) {
                    ShimmerBlock(Modifier.width(dims.skeleton.lineWidth).height(dims.skeleton.field))
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ShimmerFormPreview() {
    SecuroTheme {
        Surface { ShimmerForm(fields = 3) }
    }
}

@PreviewLightDark
@Composable
private fun ShimmerLinesPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ShimmerLines(Modifier.padding(dims.spacing.l), lines = 3)
        }
    }
}

@PreviewLightDark
@Composable
private fun ShimmerTilesPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ShimmerTiles(Modifier.padding(dims.spacing.l), headers = listOf(dims.skeleton.summary), sections = 1, rows = 1)
        }
    }
}

@PreviewLightDark
@Composable
private fun ShimmerColumnsPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ShimmerColumns(
                listOf(listOf(dims.skeleton.chart, dims.skeleton.cardSmall), listOf(dims.skeleton.cardTall)),
                Modifier.padding(dims.spacing.l),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun ShimmerListOrTilesPreview() {
    SecuroTheme {
        Surface { ShimmerListOrTiles(heightRatio = COMPACT_TILE_RATIO) }
    }
}

@PreviewLightDark
@Composable
private fun ShimmerTextLinePreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            ShimmerContainer(Modifier.padding(dims.spacing.l)) {
                Column {
                    ShimmerTextLine(dims.skeleton.titleWidth, MaterialTheme.typography.labelMedium)
                    ShimmerTextLine(dims.skeleton.shortLineWidth, MaterialTheme.typography.titleLarge)
                    ShimmerTextLine(dims.skeleton.lineWidth, MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
