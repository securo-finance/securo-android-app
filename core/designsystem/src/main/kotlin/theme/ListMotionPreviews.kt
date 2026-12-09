package com.usesecuro.core.designsystem.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark

@PreviewLightDark
@Composable
private fun MovingCellPreview() {
    SecuroTheme {
        Surface {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(MaterialTheme.dims.spacing.l),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m),
            ) {
                items(listOf("A cell", "Another cell", "A third"), key = { it }) { text ->
                    MovingCell { Text(text, Modifier.padding(MaterialTheme.dims.spacing.s)) }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun MovingItemPreview() {
    SecuroTheme {
        Surface {
            LazyColumn(contentPadding = PaddingValues(MaterialTheme.dims.spacing.l)) {
                rowItems(listOf("A row", "Another row", "A third"), key = { it }) { text ->
                    MovingItem { Text(text, Modifier.padding(MaterialTheme.dims.spacing.s)) }
                }
            }
        }
    }
}
