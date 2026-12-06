package com.usesecuro.feature.goals.ui.editor

import com.usesecuro.core.ui.sheet.SheetTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.TintedAvatar
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.goals.ui.GoalIcons
import com.usesecuro.feature.goals.ui.R
import com.usesecuro.feature.goals.ui.goalIcon
import com.usesecuro.feature.goals.ui.goalIconLabel
import com.usesecuro.core.ui.R as CoreR

/**
 * The goal's icon as one row, like the category form's: the icon on the same two-tone round tile the
 * goals list draws (so the form previews the goal as it will look there), its name and "Change
 * icon", opening a sheet with the goal icons (the inline grid took three rows).
 */
@Composable
internal fun GoalIconField(
    icon: String,
    color: Color,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = modifier.clickable { open = true }.padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        TintedAvatar(goalIcon(icon), color, size = dims.avatar.xxl)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.feature_goals_ui_icon),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(goalIconLabel(icon)), style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(onClick = {
            open = true
        }) { Text(stringResource(CoreR.string.core_ui_icon_change)) }
    }
    if (open) {
        SecuroBottomSheet(onDismiss = { open = false }) {
            SheetTitle(stringResource(R.string.feature_goals_ui_icon))
            Column(
                // Scrolls when the icons don't fit (landscape): the rest was cut off.
                Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = dims.spacing.xl).padding(bottom = dims.spacing.xl)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
            ) {
                FlowRow(
                    Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
                ) {
                    GoalIcons.forEach { (name, _) ->
                        val label = stringResource(goalIconLabel(name))
                        val selected = icon == name
                        IconTile(
                            icon = name,
                            background = if (selected) color else MaterialTheme.colorScheme.surfaceContainerHighest,
                            tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        open = false
                                        onSelect(name)
                                    },
                                )
                                .semantics { contentDescription = label },
                        )
                    }
                }
            }
        }
    }
}

/** A goal icon on a rounded square: a cell of the picker grid, like the category icon picker's. */
@Composable
private fun IconTile(icon: String, background: Color, tint: Color, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Box(
        modifier
            .size(dims.avatar.extraLarge)
            .background(background, RoundedCornerShape(dims.corner.mediumLarge)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(goalIcon(icon), contentDescription = null, tint = tint)
    }
}
