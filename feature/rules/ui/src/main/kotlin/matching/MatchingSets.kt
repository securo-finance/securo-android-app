package com.usesecuro.feature.rules.ui.matching

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.ui.layout.SectionHeading
import androidx.compose.ui.semantics.contentDescription
import com.usesecuro.core.designsystem.component.SecuroSwitch
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.wideContentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.feature.rules.ui.matching.editor.OUTCOME_LINK
import com.usesecuro.core.designsystem.theme.INACTIVE_ALPHA
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import com.usesecuro.feature.rules.ui.CardLine
import com.usesecuro.core.designsystem.component.TileCard
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchingSet
import com.usesecuro.feature.rules.ui.R
import com.usesecuro.feature.rules.ui.RuleNames
import com.usesecuro.core.designsystem.icon.SecuroIcons
import androidx.compose.ui.res.vectorResource

internal class MatchingSetActions(
    val onOpen: (node: String, ruleId: String?) -> Unit = { _, _ -> },
    val onToggle: (MatchRule) -> Unit = {},
    val onMove: (MatchingSet, Int, Int) -> Unit = { _, _, _ -> },
    val onReset: (node: String, id: String) -> Unit = { _, _ -> },
    val onDelete: (MatchRule) -> Unit = {},
    val onExport: (node: String) -> Unit = {},
    val onImport: (node: String) -> Unit = {},
)

/**
 * The web's matching-rule cards, one per set, under the categorization rules. Every item moves with
 * `ListMotion`: a rule moved up or down glides to its new place (the eye follows it instead of
 * re-reading the list), and a deleted rule's neighbours, the next set and its discarded chips close
 * the gap together instead of one part snapping under the others.
 */
internal fun LazyListScope.matchingSets(
    sets: List<MatchingSet>,
    names: RuleNames,
    working: Boolean,
    actions: MatchingSetActions,
    /** Over two columns of rule cards (a tablet in landscape): as wide as they are. */
    wide: Boolean = false,
) {
    sets.filter { it.active }.forEach { set ->
        item(key = "set-${set.node}") { SetHeader(set, actions, wide, listItemMotion()) }
        if (wide) {
            // Cards two to a line, like the categorization rules above; each keeps its place number.
            items(set.rules.withIndex().chunked(2), key = { pair -> "match-${set.node}-${pair.first().value.id}" }) { pair ->
                CardLine(listItemMotion()) {
                    pair.forEach { (index, rule) ->
                        MatchRuleRow(set, index, rule, names, working, actions, card = true, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            itemsIndexed(
                set.rules,
                key = { _, rule -> "match-${set.node}-${rule.id}" }) { index, rule ->
                MatchRuleRow(set, index, rule, names, working, actions, card = false, modifier = listItemMotion())
            }
        }
        if (set.rules.isEmpty()) {
            item(key = "set-empty-${set.node}") {
                Text(
                    stringResource(R.string.feature_rules_ui_match_none_left),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = listItemMotion().listWidth(wide).padding(
                        horizontal = MaterialTheme.dims.spacing.l,
                        vertical = MaterialTheme.dims.spacing.s
                    ),
                )
            }
        }
        if (set.discarded.isNotEmpty()) {
            item(key = "set-discarded-${set.node}") {
                if (LocalWorkspaceAccess.current.canWrite) Discarded(
                    set,
                    working,
                    actions,
                    wide,
                    listItemMotion(),
                )
            }
        }
    }
}

@Composable
internal fun SectionTitle(
    title: String,
    hint: String?,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val dims = MaterialTheme.dims
    Row(
        modifier.padding(
            start = dims.spacing.l,
            end = dims.spacing.xs,
            top = dims.spacing.lPlus,
            bottom = dims.spacing.xs
        ), verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            // The app's section heading (titleSmall in the primary color), like every list's.
            SectionHeading(title)
            hint?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        action?.invoke()
    }
}

@Composable
private fun SetHeader(set: MatchingSet, actions: MatchingSetActions, wide: Boolean, modifier: Modifier = Modifier) {
    val canWrite = LocalWorkspaceAccess.current.canWrite
    var menu by remember { mutableStateOf(false) }
    SectionTitle(
        title = set.node.setTitleRes?.let { stringResource(it) } ?: set.node,
        hint = set.node.setHintRes?.let { stringResource(it) },
        modifier = modifier.listWidth(wide),
    ) {
        if (canWrite) {
            IconButton(onClick = { actions.onOpen(set.node, null) }) {
                Icon(
                    Icons.Rounded.Add,
                    stringResource(R.string.feature_rules_ui_match_new)
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    Icons.Rounded.MoreVert,
                    stringResource(R.string.feature_rules_ui_more)
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
                CappedFontScale {
                    Item(R.string.feature_rules_ui_export, Icons.Rounded.Download) {
                        menu = false
                        actions.onExport(set.node)
                    }
                    if (canWrite) {
                        Item(R.string.feature_rules_ui_import, ImageVector.vectorResource(SecuroIcons.Import)) {
                            menu = false
                            actions.onImport(set.node)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Item(label: Int, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
        onClick = onClick
    )
}

@Composable
private fun MatchRuleRow(
    set: MatchingSet,
    index: Int,
    rule: MatchRule,
    names: RuleNames,
    working: Boolean,
    actions: MatchingSetActions,
    /** A card in the two-column lines of wide windows, instead of a list row. */
    card: Boolean,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    if (card) {
        TileCard(modifier) { MatchRuleContent(set, index, rule, names, working, actions, Modifier.fillMaxHeight()) }
        return
    }
    Column(modifier.contentWidth()) {
        MatchRuleContent(set, index, rule, names, working, actions)
        HorizontalDivider(
            Modifier.padding(start = dims.layout.dividerInsetNarrow),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

/** A matching rule: its place, name and badges, what it matches, its switch and its menu. */
@Composable
private fun MatchRuleContent(
    set: MatchingSet,
    index: Int,
    rule: MatchRule,
    names: RuleNames,
    working: Boolean,
    actions: MatchingSetActions,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val canWrite = LocalWorkspaceAccess.current.canWrite
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clickable { actions.onOpen(set.node, rule.id) }.padding(
            start = dims.spacing.l,
            end = dims.spacing.xs,
            top = dims.spacing.sPlus,
            bottom = dims.spacing.sPlus
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Text(
            "${index + 1}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(dims.component.positionColumnWidth),
        )
        Column(
            Modifier.weight(1f).alpha(if (rule.enabled) 1f else INACTIVE_ALPHA),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xxsPlus)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    ruleName(rule),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                OutcomeBadge(rule.outcome)
                if (rule.customised) StatusBadge(
                    stringResource(if (rule.isShipped) R.string.feature_rules_ui_match_changed else R.string.feature_rules_ui_match_yours),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                if (!rule.enabled) StatusBadge(
                    stringResource(R.string.feature_rules_ui_inactive),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
            Text(
                matchSummary(rule.trigger, rule.conditions, names),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canWrite) {
            // On / off is a Switch, like the categorization rules.
            val toggleLabel =
                stringResource(if (rule.enabled) R.string.feature_rules_ui_turn_off else R.string.feature_rules_ui_turn_on)
            SecuroSwitch(
                checked = rule.enabled,
                onCheckedChange = { actions.onToggle(rule) },
                enabled = !working,
                modifier = Modifier.semantics { contentDescription = toggleLabel },
            )
        }
        if (canWrite) Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    Icons.Rounded.MoreVert,
                    stringResource(R.string.feature_rules_ui_more)
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
                CappedFontScale {
                    if (set.rules.size > 1) {
                        Item(
                            R.string.feature_rules_ui_match_move_up,
                            Icons.Rounded.ArrowUpward,
                            enabled = index > 0 && !working
                        ) {
                            menu = false
                            actions.onMove(set, index, -1)
                        }
                        Item(
                            R.string.feature_rules_ui_match_move_down,
                            Icons.Rounded.ArrowDownward,
                            enabled = index < set.rules.lastIndex && !working
                        ) {
                            menu = false
                            actions.onMove(set, index, 1)
                        }
                    }
                    if (rule.customised && rule.isShipped) {
                        Item(
                            R.string.feature_rules_ui_match_restore,
                            Icons.Rounded.Restore,
                            enabled = !working
                        ) {
                            menu = false
                            actions.onReset(set.node, rule.id)
                        }
                    }
                    Item(
                        R.string.feature_rules_ui_delete,
                        Icons.Rounded.Delete,
                        enabled = !working
                    ) {
                        menu = false
                        actions.onDelete(rule)
                    }
                }
            }
        }
    }
}

/** "Links" binds on its own; "Suggests" asks in the queue. */
@Composable
internal fun OutcomeBadge(outcome: String) {
    if (outcome == OUTCOME_LINK) {
        StatusBadge(
            stringResource(R.string.feature_rules_ui_match_outcome_link),
            SecuroTheme.extendedColors.income,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    } else {
        StatusBadge(
            stringResource(R.string.feature_rules_ui_match_outcome_suggest),
            SecuroTheme.extendedColors.warning,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }
}

@Composable
private fun Discarded(set: MatchingSet, working: Boolean, actions: MatchingSetActions,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Column(
        modifier.listWidth(wide).padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
    ) {
        Text(
            stringResource(R.string.feature_rules_ui_match_discarded),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            set.discarded.forEach { id ->
                AssistChip(
                    onClick = { actions.onReset(set.node, id) },
                    enabled = !working,
                    label = { Text(ruleName(id, null)) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Restore,
                            contentDescription = stringResource(R.string.feature_rules_ui_match_restore),
                            modifier = Modifier.size(dims.icon.medium)
                        )
                    },
                )
            }
        }
    }
}

/** A list's width, or the two columns' over rule cards ([wide]). */
private fun Modifier.listWidth(wide: Boolean): Modifier = if (wide) wideContentWidth() else contentWidth()
