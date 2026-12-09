package com.usesecuro.feature.recurring.ui

import com.usesecuro.core.designsystem.theme.MovingCell
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerTiles
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.component.edgeToEdgeItem
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.feature.recurring.navigation.RecurringEditorKey
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType

/**
 * The List view on wide windows (a tablet in landscape): the expected amounts across the width, the
 * type filter, then the active rules and the paused or ended ones, each under its heading, as
 * square-like cards in as many columns as fit.
 */
@Composable
internal fun RecurringGrid(
    uiState: RecurringUiState,
    onOpenEditor: (RecurringEditorKey) -> Unit,
    onDiscard: (String) -> Unit,
    onSelectTypeFilter: (RecurringType) -> Unit,
) {
    val dims = MaterialTheme.dims
    val side = dims.spacing.l
    val presentation = uiState.presentation
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(gridState)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(dims.layout.tileMinWidth),
        modifier = Modifier.fillMaxSize(),
        state = gridState,
        contentPadding = PaddingValues(start = side, top = dims.spacing.s, end = side, bottom = dims.layout.fabClearance),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        if (presentation == null) {
            // Its place shimmers while the rules load, so the page doesn't switch layouts.
            edgeToEdgeItem("loading", side) {
                ShimmerTiles(Modifier.padding(horizontal = side), headers = listOf(dims.skeleton.summary))
            }
            return@LazyVerticalGrid
        }
        edgeToEdgeItem("summary", side, moving = true) { SummaryCard(presentation, fillWidth = true) }
        if (presentation.priceChanges.isNotEmpty()) {
            edgeToEdgeItem("price-changes", side, moving = true) {
                PriceChangesCard(
                    presentation.priceChanges,
                    onOpen = { onOpenEditor(RecurringEditorKey(it)) },
                    fillWidth = true,
                )
            }
        }
        edgeToEdgeItem("filter", side, moving = true) { TypeFilterChips(uiState.typeFilter, onSelectTypeFilter) }
        val active = presentation.active.filter { uiState.typeFilter == null || it.type == uiState.typeFilter }
        val inactive = presentation.inactive.filter { uiState.typeFilter == null || it.type == uiState.typeFilter }
        if (active.isEmpty() && inactive.isEmpty()) {
            edgeToEdgeItem("filter-empty", side, moving = true) {
                Text(
                    stringResource(
                        if (uiState.typeFilter == RecurringType.INCOME) {
                            R.string.feature_recurring_ui_filter_no_income
                        } else {
                            R.string.feature_recurring_ui_filter_no_expenses
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = side, vertical = dims.spacing.xl),
                )
            }
        }
        section("active", R.string.feature_recurring_ui_section_active, active, side, onOpenEditor, onDiscard)
        section("inactive", R.string.feature_recurring_ui_section_inactive, inactive, side, onOpenEditor, onDiscard)
    }
}

private fun LazyGridScope.section(
    key: String,
    title: Int,
    rules: List<RecurringTransaction>,
    side: androidx.compose.ui.unit.Dp,
    onOpenEditor: (RecurringEditorKey) -> Unit,
    onDiscard: (String) -> Unit,
) {
    if (rules.isEmpty()) return
    edgeToEdgeItem("$key-header", side, moving = true) { SectionHeader(title) }
    items(rules, key = { it.id }) { rule ->
        // Picking a type filter glides the rules that stay into place instead of jumping.
        MovingCell { RecurringTile(rule, onClick = { onOpenEditor(RecurringEditorKey(rule.id)) }, onDiscard = { onDiscard(rule.id) }) }
    }
}

/**
 * One recurring transaction as a square-like card: its category, what it is, how often and from
 * which account, its badges, and the amount at the bottom with the next date (active ones).
 */
@Composable
private fun RecurringTile(rule: RecurringTransaction, onClick: () -> Unit, onDiscard: () -> Unit) {
    val dims = MaterialTheme.dims
    TileCard {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare()
                .clickable(onClick = onClick)
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            CategoryAvatar(icon = rule.categoryIcon, color = rule.categoryColor ?: RULE_COLOR)
            Spacer(Modifier.size(dims.spacing.xs))
            Text(rule.description, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(stringResource(rule.frequency.labelRes), rule.accountName).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Badges(rule)
            // The amount sits at the bottom, however much text there is above it.
            Spacer(Modifier.weight(1f))
            Text(
                amountLabel(rule),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    !rule.isActive -> MaterialTheme.colorScheme.outline
                    rule.type == RecurringType.INCOME -> SecuroTheme.extendedColors.income
                    else -> SecuroTheme.extendedColors.expense
                },
                maxLines = 1,
            )
            if (rule.isActive) NextOccurrence(rule)
            SyncNote(rule, onDiscard, inset = false)
        }
    }
}
