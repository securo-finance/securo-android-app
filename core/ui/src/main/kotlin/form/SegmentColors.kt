package com.usesecuro.core.ui.form

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.runtime.Composable

/**
 * Colors for a segmented row that drops Material's check mark (`icon = {}`) to give its labels
 * the room. Without the check, the fill alone told the chosen segment apart, and the other
 * labels were as strong as the chosen one. Here they step back to `onSurfaceVariant`, like the
 * app's tabs and the web's tab lists, so the choice reads by two cues: fill and label contrast.
 */
@Composable
fun checklessSegmentColors(): SegmentedButtonColors = SegmentedButtonDefaults.colors(
    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)
