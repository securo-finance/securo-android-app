package com.usesecuro.feature.transactions.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims

/**
 * Search, in view at the top of the list instead of behind an icon: a field-shaped pill that opens
 * the search screen (where the keyboard comes up), with the same hint that screen's field shows.
 */
@Composable
internal fun TransactionsSearchEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val hint = stringResource(R.string.feature_transactions_ui_search)
    // Centered on wide windows, like the month strip and the chips under it.
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Surface(
        shape = CircleShape,
        // Drawn like the filter chips under it (surface with a thin outline), so the header reads
        // as one family of controls rather than a new tinted block.
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(dims.border.thin, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.xs),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = dims.layout.minTouchTarget)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = dims.spacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(dims.icon.large),
            )
            Text(
                hint,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    }
}
