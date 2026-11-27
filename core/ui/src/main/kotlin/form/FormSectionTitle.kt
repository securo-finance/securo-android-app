package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.theme.dims

/**
 * A titled group inside a form ("Icon", "Color", "Valuation", "Conditions"): the same style in
 * every form (titleSmall, onSurface), with a little more room above than between fields, so the
 * group reads as its own block. A heading for screen readers.
 */
@Composable
fun FormSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .padding(top = MaterialTheme.dims.spacing.xs)
            .semantics { heading() },
    )
}
