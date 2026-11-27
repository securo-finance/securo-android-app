package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The app's card: filled with the raised surface (`surfaceContainerLow`), for summaries, charts,
 * detail sections and settings groups. Material's `Card` with no colors uses
 * `surfaceContainerHighest`, a lighter grey than every other card in the app.
 */
@Composable
fun SecuroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        content = content,
    )
}
