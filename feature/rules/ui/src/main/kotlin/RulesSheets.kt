package com.usesecuro.feature.rules.ui

import com.usesecuro.core.ui.sheet.SheetChoice
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.feature.rules.repositoryapi.RulePack
import com.usesecuro.core.ui.sheet.SheetTitle

internal data class SheetOption(
    val id: String?,
    val label: String,
    val icon: String? = null,
    val color: String? = null
)

/** A selectable list in a bottom sheet, like the transactions filters. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OptionsSheet(
    title: String,
    options: List<SheetOption>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
    ascending: Boolean? = null,
) {
    val dims = MaterialTheme.dims
    // Full height only: dragged open from half height, Material 3 (1.5 alpha) stopped taking taps.
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(title)
        LazyColumn(
            Modifier.selectableGroup().navigationBarsPadding().padding(bottom = dims.spacing.l)
        ) {
            items(options, key = { it.id ?: "" }) { option ->
                val isSelected = option.id == selected
                SheetChoice(
                    option.label,
                    selected = isSelected,
                    onClick = { onSelect(option.id) },
                    leading = option.color?.let { color ->
                        { CategoryAvatar(option.icon, color, size = dims.avatar.extraSmall) }
                    },
                    trailing = if (isSelected && ascending != null) {
                        {
                            Icon(
                                if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                contentDescription = stringResource(if (ascending) R.string.feature_rules_ui_ascending else R.string.feature_rules_ui_descending),
                                modifier = Modifier.size(dims.icon.medium),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** The web's rule packs dialog: a country's ready-made rules, installed in one tap. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PacksSheet(
    packs: List<RulePack>?,
    working: Boolean,
    onInstall: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    var createCategories by rememberSaveable { mutableStateOf(true) }
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        Column(Modifier.navigationBarsPadding().padding(bottom = dims.spacing.l)) {
            SheetTitle(stringResource(R.string.feature_rules_ui_packs))
            Row(
                Modifier.fillMaxWidth().toggleable(
                    value = createCategories,
                    role = Role.Switch,
                    onValueChange = { createCategories = it })
                    .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
            ) {
                Text(
                    stringResource(R.string.feature_rules_ui_create_categories),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                SecuroSwitch(
                    modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                    checked = createCategories,
                    onCheckedChange = null
                )
            }
            if (packs == null) {
                ShimmerList(rows = 3)
            } else {
                LazyColumn {
                    items(packs, key = { it.code }) { pack ->
                        Row(
                            Modifier.fillMaxWidth().padding(
                                horizontal = dims.spacing.xl,
                                vertical = dims.spacing.sPlus
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
                        ) {
                            Box(
                                Modifier.size(dims.avatar.medium),
                                contentAlignment = Alignment.Center
                            ) { Text(pack.flag, style = MaterialTheme.typography.headlineSmall) }
                            Column(Modifier.weight(1f)) {
                                Text(pack.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    pluralStringResource(
                                        R.plurals.feature_rules_ui_pack_rule_count,
                                        pack.ruleCount,
                                        pack.ruleCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (pack.installed) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)
                                ) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = SecuroTheme.extendedColors.income,
                                        modifier = Modifier.size(dims.icon.medium)
                                    )
                                    Text(
                                        stringResource(R.string.feature_rules_ui_installed),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SecuroTheme.extendedColors.income
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onInstall(pack.code, createCategories) },
                                    enabled = !working
                                ) { Text(stringResource(R.string.feature_rules_ui_install)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
