package com.usesecuro.feature.rules.ui

import com.usesecuro.core.ui.layout.SortDirectionArrow
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.component.ShimmerColumns
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.ui.graphics.graphicsLayer
import com.usesecuro.core.ui.transition.selectionDimmedAlpha
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import com.usesecuro.core.designsystem.component.filterRowArrangement
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.format.readAs
import com.usesecuro.core.ui.format.spokenArrows
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.component.isExpandedWindow
import com.usesecuro.core.designsystem.theme.wideContentWidth
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import com.usesecuro.core.designsystem.component.TileCard
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.style.TextAlign
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.rules.repositoryapi.Rule

@Composable
internal fun MenuItem(
    label: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
internal fun FilterRow(uiState: RulesUiState, onOpen: (FilterSheet) -> Unit) {
    val dims = MaterialTheme.dims
    val filters = uiState.filters
    FlowRow(
        // The whole width on expanded windows, so the chips center on the screen over the cards.
        modifier = (if (isExpandedWindow()) Modifier.fillMaxWidth() else Modifier.contentWidth())
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.xs),

        horizontalArrangement = filterRowArrangement(dims.spacing.s),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.xs),
    ) {
        // First, like the Transactions view's: the filter icon (here the action), then the category.
        val actionLabel = filters.action?.let { stringResource(it.labelRes) }
            ?: stringResource(R.string.feature_rules_ui_action)
        FilterChip(
            selected = filters.action != null,
            onClick = { onOpen(FilterSheet.ACTION) },
            label = {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.medium)
                )
            },
            modifier = Modifier.semantics { contentDescription = actionLabel },
        )
        DropdownChip(
            label = filters.categoryId?.let(uiState.names.categories::get)?.name
                ?: stringResource(R.string.feature_rules_ui_category),
            selected = filters.categoryId != null,
            onClick = { onOpen(FilterSheet.CATEGORY) },
        )
        FilterChip(
            selected = filters.sort != RuleSort.PRIORITY || !filters.ascending,
            onClick = { onOpen(FilterSheet.SORT) },
            label = { Text(stringResource(filters.sort.labelRes)) },
            leadingIcon = {
                Icon(
                    Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.medium)
                )
            },
            // The arrow turns when the order flips; TalkBack hears "ascending"/"descending", not "arrow".
            trailingIcon = {
                SortDirectionArrow(
                    filters.ascending,
                    contentDescription = stringResource(
                        if (filters.ascending) R.string.feature_rules_ui_ascending else R.string.feature_rules_ui_descending,
                    ),
                    modifier = Modifier.size(dims.icon.medium),
                )
            },
        )

    }
}

@Composable
internal fun DropdownChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = {
            Icon(
                Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                modifier = Modifier.size(dims.icon.medium)
            )
        },
    )
}

/**
 * A rule's row; without [onToggle] (search results) it has no power button. [onLongClick] starts
 * a selection; while [selecting], a checkbox takes the power button's place.
 */
@Composable
internal fun RuleRow(
    rule: Rule,
    names: RuleNames,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onToggle: (() -> Unit)? = null,
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** A card in the two-column grid of wide windows, instead of a list row. */
    card: Boolean = false,
) {
    val dims = MaterialTheme.dims
    if (card) {
        TileCard(modifier, selected = selected) {
            RuleRowContent(rule, names, onClick, enabled, onToggle, selecting, selected, onLongClick, card = true, modifier = Modifier.fillMaxHeight())
        }
        return
    }
    // The rule's editor grows out of its row (not while picking rows).
    val growsFrom = containerTransformSource(ContainerTransform.rule(rule.id), enabled = !selecting)
    Column(modifier.then(growsFrom).contentWidth()) {
        RuleRowContent(rule, names, onClick, enabled, onToggle, selecting, selected, onLongClick, card = false)
        HorizontalDivider(
            Modifier.padding(start = dims.spacing.l),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun RuleRowContent(
    rule: Rule,
    names: RuleNames,
    onClick: () -> Unit,
    enabled: Boolean,
    onToggle: (() -> Unit)?,
    selecting: Boolean,
    selected: Boolean,
    onLongClick: (() -> Unit)?,
    card: Boolean,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Row(
        modifier
            .fillMaxWidth()
            .background(if (selected && !card) MaterialTheme.colorScheme.primary.copy(alpha = SELECTED_ALPHA) else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = if (onLongClick != null) stringResource(R.string.feature_rules_ui_select) else null,
            )
            .padding(
                start = dims.spacing.l,
                end = dims.spacing.xs,
                top = dims.spacing.sPlus,
                bottom = dims.spacing.sPlus
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xxsPlus)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
            ) {
                Text(
                    rule.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!rule.isActive) StatusBadge(
                    stringResource(R.string.feature_rules_ui_inactive),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                StatusBadge(
                    stringResource(R.string.feature_rules_ui_priority_badge, rule.priority),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
            Text(
                conditionSummary(rule, names),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val actions = actionsSummary(rule, names)
            Text(
                actions,
                // "→ Groceries" is heard "to Groceries", not "right arrow Groceries".
                Modifier.readAs(spokenArrows(actions)),
                style = MaterialTheme.typography.bodySmall,
                color = SecuroTheme.extendedColors.income,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selecting) {
            Checkbox(checked = selected, onCheckedChange = { onClick() })
        } else if (onToggle != null) {
            // On / off is a Switch, as Material shows a setting that is on or off.
            val toggleLabel =
                stringResource(if (rule.isActive) R.string.feature_rules_ui_turn_off else R.string.feature_rules_ui_turn_on)
            SecuroSwitch(
                checked = rule.isActive,
                onCheckedChange = { onToggle() },
                enabled = enabled,
                modifier = Modifier.padding(end = dims.spacing.m)
                    .semantics { contentDescription = toggleLabel },
            )
        }
    }
}

@Composable
@ReadOnlyComposable
internal fun messageText(message: RulesMessage): String = when (message) {
    is RulesMessage.Saved -> when {
        message.applied > 0 -> pluralStringResource(
            if (message.isNew) R.plurals.feature_rules_ui_created_applied else R.plurals.feature_rules_ui_updated_applied,
            message.applied,
            message.applied,
        )

        message.isNew -> stringResource(R.string.feature_rules_ui_created)
        else -> stringResource(R.string.feature_rules_ui_updated)
    }

    is RulesMessage.TurnedOn -> stringResource(if (message.on) R.string.feature_rules_ui_turned_on else R.string.feature_rules_ui_turned_off)
    RulesMessage.Deleted -> stringResource(R.string.feature_rules_ui_deleted)
    is RulesMessage.BulkTurnedOn -> pluralStringResource(
        if (message.on) R.plurals.feature_rules_ui_bulk_turned_on else R.plurals.feature_rules_ui_bulk_turned_off,
        message.count,
        message.count
    )

    is RulesMessage.BulkDeleted -> pluralStringResource(
        R.plurals.feature_rules_ui_bulk_deleted,
        message.count,
        message.count
    )

    is RulesMessage.TransfersLinked -> if (message.pairs == 0) {
        stringResource(R.string.feature_rules_ui_scan_transfers_none)
    } else {
        pluralStringResource(R.plurals.feature_rules_ui_scan_transfers_found, message.pairs, message.pairs)
    }

    is RulesMessage.Applied -> pluralStringResource(
        R.plurals.feature_rules_ui_applied,
        message.count,
        message.count
    )

    RulesMessage.Exported -> stringResource(R.string.feature_rules_ui_exported)
    is RulesMessage.Imported -> stringResource(
        R.string.feature_rules_ui_imported,
        message.imported,
        message.skipped
    )

    is RulesMessage.PackInstalled -> if (message.categories > 0) {
        stringResource(
            R.string.feature_rules_ui_pack_installed_categories,
            message.rules,
            message.categories
        )
    } else {
        pluralStringResource(
            R.plurals.feature_rules_ui_pack_installed,
            message.rules,
            message.rules
        )
    }

    RulesMessage.PackAlreadyInstalled -> stringResource(R.string.feature_rules_ui_pack_already_installed)
    RulesMessage.PackMissingCategories -> stringResource(R.string.feature_rules_ui_pack_missing_categories)
    RulesMessage.MatchSaved -> stringResource(R.string.feature_rules_ui_match_saved)
    RulesMessage.MatchDeleted -> stringResource(R.string.feature_rules_ui_deleted)
    RulesMessage.MatchRestored -> stringResource(R.string.feature_rules_ui_match_restored)
    RulesMessage.MatchExported -> stringResource(R.string.feature_rules_ui_match_exported)
    is RulesMessage.MatchImported -> stringResource(
        R.string.feature_rules_ui_imported,
        message.imported,
        message.skipped
    )

    RulesMessage.Linked -> stringResource(R.string.feature_rules_ui_queue_linked)
    RulesMessage.Declined -> stringResource(R.string.feature_rules_ui_queue_declined)
    is RulesMessage.Failed -> message.detail ?: stringResource(message.error.messageRes)
    is RulesMessage.FileFailed -> fileProblemText(message.problem, message.limitBytes)
}

@Composable
internal fun RulesTabs(
    selected: RulesTab,
    waiting: Int,
    onSelect: (RulesTab) -> Unit,
    enabled: Boolean = true,
) {
    val dims = MaterialTheme.dims
    // Off (and dimmed) while rules are selected, like every screen's tabs in a selection mode.
    val alpha = selectionDimmedAlpha(dimmed = !enabled)
    PrimaryTabRow(
        selectedTabIndex = selected.ordinal,
        modifier = Modifier.graphicsLayer { this.alpha = alpha },
    ) {
        RulesTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                enabled = enabled,
                onClick = { onSelect(tab) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
                    ) {
                        Text(
                            stringResource(
                                when (tab) {
                                    RulesTab.RULES -> R.string.feature_rules_ui_tab_rules
                                    RulesTab.QUEUE -> R.string.feature_rules_ui_tab_queue
                                    RulesTab.HISTORY -> R.string.feature_rules_ui_tab_history
                                },
                            ),
                            maxLines = 1,
                        )
                        if (tab == RulesTab.QUEUE && waiting > 0) {
                            // Qualified: this file's own Badge is the rows' pill.
                            androidx.compose.material3.Badge(
                                containerColor = SecuroTheme.extendedColors.warning,
                                contentColor = Color.White
                            ) { Text("$waiting") }
                        }
                    }
                },
            )
        }
    }
}

internal val RuleSort.labelRes: Int
    get() = when (this) {
        RuleSort.PRIORITY -> R.string.feature_rules_ui_sort_priority
        RuleSort.NAME -> R.string.feature_rules_ui_sort_name
        RuleSort.CATEGORY -> R.string.feature_rules_ui_sort_category
    }

/** The list's Action, Category or Sort sheet; picking an option applies it and closes the sheet. */
@Composable
internal fun RulesFilterSheet(
    open: FilterSheet,
    uiState: RulesUiState,
    actions: RulesActions,
    onDismiss: () -> Unit,
) {
    val filters = uiState.filters
    val close = onDismiss
    when (open) {
        FilterSheet.ACTION -> OptionsSheet(
            title = stringResource(R.string.feature_rules_ui_action),
            options = listOf(
                SheetOption(
                    null,
                    stringResource(R.string.feature_rules_ui_all_actions)
                )
            ) +
                    com.usesecuro.feature.rules.repositoryapi.ActionOp.entries.map {
                        SheetOption(
                            it.name,
                            stringResource(it.labelRes)
                        )
                    },
            selected = filters.action?.name,
            onSelect = { id ->
                close()
                actions.onFiltersChange(filters.copy(action = id?.let(com.usesecuro.feature.rules.repositoryapi.ActionOp::valueOf)))
            },
            onDismiss = close,
        )

        FilterSheet.CATEGORY -> OptionsSheet(
            title = stringResource(R.string.feature_rules_ui_category),
            options = listOf(
                SheetOption(
                    null,
                    stringResource(R.string.feature_rules_ui_all_categories)
                )
            ) +
                    uiState.usedCategories.map {
                        SheetOption(
                            it.id,
                            it.name,
                            icon = it.icon,
                            color = it.color
                        )
                    },
            selected = filters.categoryId,
            onSelect = { id ->
                close()
                actions.onFiltersChange(filters.copy(categoryId = id))
            },
            onDismiss = close,
        )

        FilterSheet.SORT -> OptionsSheet(
            title = stringResource(R.string.feature_rules_ui_sort),
            options = RuleSort.entries.map {
                SheetOption(
                    it.name,
                    stringResource(it.labelRes)
                )
            },
            selected = filters.sort.name,
            // Picking the current sort again flips its direction, like the web's buttons.
            ascending = filters.ascending,
            onSelect = { id ->
                close()
                val sort = RuleSort.valueOf(id!!)
                actions.onFiltersChange(
                    filters.copy(
                        sort = sort,
                        ascending = if (sort == filters.sort) !filters.ascending else true
                    )
                )
            },
            onDismiss = close,
        )
    }
}

/** The list's filter and sort sheets. */
internal enum class FilterSheet { ACTION, CATEGORY, SORT }

/** A selected row's tint. */
private const val SELECTED_ALPHA = 0.08f

/** Warns that the rules export is plain, unencrypted JSON before it is saved (SECURITY_PENDING item G). */
@Composable
internal fun RuleExportWarningDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SecuroAlertDialog(
        title = stringResource(R.string.feature_rules_ui_export),
        confirmText = stringResource(R.string.feature_rules_ui_export),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_rules_ui_cancel),
        text = stringResource(R.string.feature_rules_ui_export_plaintext_warning),
    )
}

/** Which export the unencrypted-file warning is open for. */
internal enum class PendingExport { RULES, MATCHING }

internal const val EXPORT_FILE_NAME = "securo-categorization-rules.json"
internal const val MATCH_EXPORT_FILE_NAME = "securo-reconciliation-rules.json"

/**
 * The "saved unencrypted" confirmation for the categorization and reconciliation rule exports
 * (SECURITY_PENDING item G); on confirm it opens the right "Save as" launcher.
 */
@Composable
internal fun RulesExportWarning(
    pending: PendingExport?,
    rulesExport: ManagedActivityResultLauncher<String, Uri?>,
    matchExport: ManagedActivityResultLauncher<String, Uri?>,
    onDismiss: () -> Unit,
) {
    if (pending == null) return
    RuleExportWarningDialog(
        onConfirm = {
            onDismiss()
            when (pending) {
                PendingExport.RULES -> rulesExport.launch(EXPORT_FILE_NAME)
                PendingExport.MATCHING -> matchExport.launch(MATCH_EXPORT_FILE_NAME)
            }
        },
        onDismiss = onDismiss,
    )
}

/**
 * The rules as list rows, or ([twoColumns], a tablet in landscape) as cards two to a line, each pair
 * as tall as its taller rule and the lines at most two columns wide. [row] draws one rule with the
 * modifier and card flag it's given.
 */
internal fun LazyListScope.ruleItems(
    rules: List<Rule>,
    twoColumns: Boolean,
    row: @Composable (rule: Rule, modifier: Modifier, card: Boolean) -> Unit,
) {
    if (!twoColumns) {
        items(rules, key = { it.id }) { rule -> row(rule, listItemMotion(), false) }
        return
    }
    items(rules.chunked(2), key = { pair -> "pair-" + pair.first().id }) { pair ->
        CardLine(listItemMotion()) {
            pair.forEach { rule -> row(rule, Modifier.weight(1f).fillMaxHeight(), true) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * One line of rule cards, at most two columns wide: as tall as its tallest card, with room around
 * the cards like the other grids of cards.
 */
@Composable
internal fun CardLine(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        modifier.wideContentWidth().height(IntrinsicSize.Min).padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
        content = content,
    )
}

/** The rules loading: rows, or on expanded windows ([twoColumns]) cards two to a line, like [ruleItems]. */
@Composable
internal fun RulesLoading(twoColumns: Boolean) {
    val dims = MaterialTheme.dims
    if (twoColumns) {
        val cards = List(RULE_SKELETON_CARDS) { dims.skeleton.cardTall }
        ShimmerColumns(listOf(cards, cards), Modifier.wideContentWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.s))
    } else {
        ShimmerList()
    }
}

/**
 * No rules yet, or none for these filters. Filters that match nothing aren't a dead end: one tap
 * brings every rule back, like the web's "Clear filters", and the "no match" line keeps its title
 * weight so it reads at once as the answer.
 */
@Composable
internal fun RulesEmptyState(filtering: Boolean, onClearFilters: () -> Unit) {
    val dims = MaterialTheme.dims
    Column(
        Modifier.contentWidth().padding(dims.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Text(
            stringResource(if (filtering) R.string.feature_rules_ui_no_match else R.string.feature_rules_ui_empty),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (filtering) {
            OutlinedButton(onClick = onClearFilters) { Text(stringResource(R.string.feature_rules_ui_clear_filters)) }
        } else {
            Text(
                stringResource(R.string.feature_rules_ui_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Rule cards that shimmer in each column while the rules load. */
private const val RULE_SKELETON_CARDS = 3
