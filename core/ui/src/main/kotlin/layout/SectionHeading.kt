package com.usesecuro.core.ui.layout

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/**
 * A list section's heading ("Manual accounts", "Budgets", "Active", Preferences' "Privacy"): the
 * one style every screen uses, titleSmall in the primary color, read as a heading. Callers keep
 * their own spacing through [modifier].
 */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.semantics { heading() },
    )
}
