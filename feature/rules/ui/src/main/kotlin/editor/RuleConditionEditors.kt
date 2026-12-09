package com.usesecuro.feature.rules.ui.editor

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.checklessSegmentColors
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.form.CreateFromSearch
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.ui.account.AccountPicker
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.ui.MAX_DESCRIPTION
import com.usesecuro.feature.rules.ui.R
import com.usesecuro.feature.rules.ui.labelRes
import com.usesecuro.feature.rules.ui.newAction
import com.usesecuro.feature.rules.ui.newCondition
import com.usesecuro.feature.rules.ui.newGroup
import com.usesecuro.feature.rules.ui.opLabel
import com.usesecuro.feature.rules.ui.opsFor
import com.usesecuro.feature.rules.ui.removing
import com.usesecuro.feature.rules.ui.withField
import com.usesecuro.feature.rules.ui.withOp
import kotlinx.datetime.LocalDate

@Composable
internal fun ConditionsSection(uiState: RuleEditorUiState, onChange: (RuleForm) -> Unit) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.feature_rules_ui_conditions),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            JoinToggle(form.conditionsOp) { onChange(form.copy(conditionsOp = it)) }
        }
        form.conditions.forEachIndexed { index, node ->
            if (index > 0) Joiner(form.conditionsOp)
            when (node) {
                is RuleCondition -> ConditionCard(
                    condition = node,
                    uiState = uiState,
                    onChange = { changed ->
                        onChange(
                            form.copy(
                                conditions = form.conditions.toMutableList()
                                    .also { it[index] = changed })
                        )
                    },
                    onRemove = { onChange(form.copy(conditions = form.conditions.removing(index))) },
                )

                is RuleConditionGroup -> GroupCard(
                    group = node,
                    uiState = uiState,
                    onChange = { changed ->
                        onChange(
                            form.copy(
                                conditions = form.conditions.toMutableList()
                                    .also { it[index] = changed })
                        )
                    },
                    onRemoveChild = { child ->
                        onChange(
                            form.copy(
                                conditions = form.conditions.removing(
                                    index,
                                    child
                                )
                            )
                        )
                    },
                    onRemove = { onChange(form.copy(conditions = form.conditions.removing(index))) },
                )
            }
        }
        if (form.hasBlankCondition) {
            Text(
                stringResource(R.string.feature_rules_ui_blank_condition),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            AddButton(R.string.feature_rules_ui_add_condition) { onChange(form.copy(conditions = form.conditions + newCondition())) }
            AddButton(R.string.feature_rules_ui_add_group) { onChange(form.copy(conditions = form.conditions + newGroup())) }
        }
    }
}

@Composable
private fun AddButton(label: Int, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    TextButton(onClick = onClick) {
        Icon(
            Icons.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.size(dims.icon.medium)
        )
        Text(stringResource(label), modifier = Modifier.padding(start = dims.spacing.xsPlus))
    }
}

@Composable
private fun Joiner(op: JoinOp) {
    val dims = MaterialTheme.dims
    Text(
        stringResource(op.labelRes),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = dims.spacing.m),
    )
}

/** AND / OR, for the rule and for each group. */
@Composable
private fun JoinToggle(selected: JoinOp, onSelect: (JoinOp) -> Unit) {
    val dims = MaterialTheme.dims
    SingleChoiceSegmentedButtonRow(Modifier.width(dims.component.segmentedFieldWidth)) {
        JoinOp.entries.forEachIndexed { index, op ->
            SegmentedButton(
                selected = op == selected,
                onClick = { onSelect(op) },
                shape = SegmentedButtonDefaults.itemShape(index, JoinOp.entries.size),
                colors = checklessSegmentColors(),
                icon = {},
            ) { SegmentedLabel(stringResource(op.labelRes)) }
        }
    }
}

@Composable
private fun GroupCard(
    group: RuleConditionGroup,
    uiState: RuleEditorUiState,
    onChange: (RuleConditionGroup) -> Unit,
    onRemoveChild: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val dims = MaterialTheme.dims
    Surface(
        shape = RoundedCornerShape(dims.corner.largePlus),
        border = BorderStroke(dims.border.thin, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.feature_rules_ui_group),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                JoinToggle(group.op) { onChange(group.copy(op = it)) }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Rounded.Close,
                        stringResource(R.string.feature_rules_ui_remove_group)
                    )
                }
            }
            group.conditions.forEachIndexed { index, condition ->
                if (index > 0) Joiner(group.op)
                ConditionCard(
                    condition = condition,
                    uiState = uiState,
                    onChange = { changed ->
                        onChange(
                            group.copy(
                                conditions = group.conditions.toMutableList()
                                    .also { it[index] = changed })
                        )
                    },
                    onRemove = { onRemoveChild(index) },
                )
            }
            AddButton(R.string.feature_rules_ui_add_condition) { onChange(group.copy(conditions = group.conditions + newCondition())) }
        }
    }
}

@Composable
private fun ConditionCard(
    condition: RuleCondition,
    uiState: RuleEditorUiState,
    onChange: (RuleCondition) -> Unit,
    onRemove: () -> Unit
) {
    val dims = MaterialTheme.dims
    val field = ConditionField.fromWire(condition.field)
    val op = ConditionOp.fromWire(condition.op)
    Surface(
        shape = RoundedCornerShape(dims.corner.mediumLarge),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(
                start = dims.spacing.m,
                top = dims.spacing.s,
                bottom = dims.spacing.s,
                end = dims.spacing.xs
            ), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(
                Modifier.padding(end = dims.spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                DropdownField(
                    label = stringResource(R.string.feature_rules_ui_field),
                    selectedId = condition.field,
                    options = ConditionField.entries.map {
                        DropdownOption(
                            it.wireName,
                            stringResource(it.labelRes)
                        )
                    } +
                            listOfNotNull(
                                DropdownOption(
                                    condition.field,
                                    condition.field
                                ).takeIf { field == null }),
                    onSelect = { id ->
                        ConditionField.fromWire(id)
                            ?.let { if (it != field) onChange(condition.withField(it)) }
                    },
                    modifier = Modifier.weight(1f),
                )
                DropdownField(
                    label = stringResource(R.string.feature_rules_ui_operator),
                    selectedId = condition.op,
                    options = opsFor(field).map {
                        DropdownOption(
                            it.wireName,
                            opLabel(field, it)
                        )
                    } +
                            listOfNotNull(
                                DropdownOption(
                                    condition.op,
                                    condition.op
                                ).takeIf { op == null || op !in opsFor(field) }),
                    onSelect = { onChange(condition.copy(op = it)) },
                    modifier = Modifier.weight(1f),
                )
            }
            // The remove button sits by the value, so field and operator get the whole row (like the web on phones).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ConditionValue(condition, field, uiState, onChange) }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Rounded.Close,
                        stringResource(R.string.feature_rules_ui_remove_condition)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConditionValue(
    condition: RuleCondition,
    field: ConditionField?,
    uiState: RuleEditorUiState,
    onChange: (RuleCondition) -> Unit
) {
    val set = { value: String -> onChange(condition.copy(value = value)) }
    val label = stringResource(R.string.feature_rules_ui_value)
    val modifier = Modifier.fillMaxWidth()
    when (field) {
        ConditionField.TYPE -> DropdownField(
            label = label,
            selectedId = condition.value,
            options = listOf(
                DropdownOption("debit", stringResource(R.string.feature_rules_ui_type_expense)),
                DropdownOption("credit", stringResource(R.string.feature_rules_ui_type_income)),
            ),
            onSelect = set,
            modifier = modifier,
        )

        ConditionField.STATUS -> DropdownField(
            label = label,
            selectedId = condition.value,
            options = listOf(
                DropdownOption("pending", stringResource(R.string.feature_rules_ui_status_pending)),
                DropdownOption("posted", stringResource(R.string.feature_rules_ui_status_posted)),
            ),
            onSelect = set,
            modifier = modifier,
        )

        ConditionField.ACCOUNT -> AccountPicker(
            selectedId = condition.value.ifBlank { null },
            options = uiState.accounts,
            onSelect = { set(it.id) },
            label = stringResource(R.string.feature_rules_ui_field_account),
            modifier = modifier,
        )

        ConditionField.PAYEE -> PayeeConditionField(uiState, condition.value, set, modifier)

        ConditionField.DATE -> DatePickerField(
            label = label,
            value = runCatching { LocalDate.parse(condition.value) }.getOrNull(),
            onChange = { set(it.toString()) },
            modifier = modifier,
        )

        ConditionField.AMOUNT -> SecuroTextField(
            value = condition.value,
            onValueChange = { text ->
                set(
                    text.replace(',', '.').filter { it.isDigit() || it == '.' || it == '-' })
            },
            label = { Text(label) },
            placeholder = { Text("0.00") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            modifier = modifier,
            inputTransformation = NoLeadingZeros,
        )

        else -> SecuroTextField(
            value = condition.value,
            onValueChange = set,
            label = { Text(label) },
            placeholder = { Text(stringResource(R.string.feature_rules_ui_value_hint)) },
            singleLine = true,
            // Matched text as typed: the keyboard mustn't correct "UBER*" into a word.
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            ),
            modifier = modifier,
        )
    }
}

@Composable
internal fun ActionsSection(
    uiState: RuleEditorUiState,
    onChange: (RuleForm) -> Unit,
    actions: RuleEditorActions = RuleEditorActions()
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    // Like the web, a "Set category" list can create the category it searched for (not for viewers).
    val canCreate = LocalWorkspaceAccess.current.canWrite
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Text(
            stringResource(R.string.feature_rules_ui_actions),
            style = MaterialTheme.typography.titleSmall
        )
        form.actions.forEachIndexed { index, action ->
            ActionCard(
                action = action,
                uiState = uiState,
                onChange = { changed ->
                    onChange(
                        form.copy(
                            actions = form.actions.toMutableList().also { it[index] = changed })
                    )
                },
                onRemove = { onChange(form.copy(actions = form.actions.filterIndexed { i, _ -> i != index })) },
                createCategory = if (canCreate) {
                    CreateFromSearch(
                        uiState.categoryCreate,
                        onCreate = { name -> actions.onCreateCategory(index, name) },
                        onClearError = actions.onClearCreateError
                    )
                } else {
                    null
                },
            )
        }
        AddButton(R.string.feature_rules_ui_add_action) { onChange(form.copy(actions = form.actions + newAction())) }
    }
}

@Composable
private fun ActionCard(
    action: RuleAction,
    uiState: RuleEditorUiState,
    onChange: (RuleAction) -> Unit,
    onRemove: () -> Unit,
    createCategory: CreateFromSearch?
) {
    val dims = MaterialTheme.dims
    val op = action.knownOp
    Surface(
        shape = RoundedCornerShape(dims.corner.mediumLarge),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(
                start = dims.spacing.m,
                top = dims.spacing.s,
                bottom = dims.spacing.m,
                end = dims.spacing.xs
            ), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                DropdownField(
                    label = stringResource(R.string.feature_rules_ui_action),
                    selectedId = action.op,
                    options = ActionOp.entries.map {
                        DropdownOption(
                            it.wireName,
                            stringResource(it.labelRes)
                        )
                    } +
                            listOfNotNull(
                                DropdownOption(
                                    action.op,
                                    action.op
                                ).takeIf { op == null }),
                    onSelect = { id ->
                        ActionOp.fromWire(id)?.let { if (it != op) onChange(action.withOp(it)) }
                    },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Rounded.Close,
                        stringResource(R.string.feature_rules_ui_remove_action)
                    )
                }
            }
            Row(Modifier.padding(end = dims.spacing.s)) {
                val modifier = Modifier.fillMaxWidth()
                val value = action.value.orEmpty()
                when (op) {
                    ActionOp.IGNORE -> Text(
                        stringResource(R.string.feature_rules_ui_ignore_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    ActionOp.SET_CATEGORY -> CategoryPicker(
                        selectedId = value.ifBlank { null },
                        options = uiState.categories,
                        onSelect = { onChange(action.copy(value = it.id)) },
                        label = stringResource(R.string.feature_rules_ui_category),
                        searchHint = stringResource(R.string.feature_rules_ui_search_categories),
                        emptyText = stringResource(R.string.feature_rules_ui_no_categories),
                        modifier = modifier,
                        create = createCategory,
                    )

                    ActionOp.SET_PAYEE -> DropdownField(
                        label = stringResource(R.string.feature_rules_ui_field_payee),
                        selectedId = value.ifBlank { null },
                        options = uiState.payees,
                        onSelect = { onChange(action.copy(value = it)) },
                        modifier = modifier,
                    )

                    else -> {
                        val tooLong =
                            op == ActionOp.SET_DESCRIPTION && value.trim().length > MAX_DESCRIPTION
                        SecuroTextField(
                            value = value,
                            onValueChange = { onChange(action.copy(value = it)) },
                            label = { Text(stringResource(R.string.feature_rules_ui_value)) },
                            placeholder = {
                                Text(stringResource(if (op == ActionOp.SET_DESCRIPTION) R.string.feature_rules_ui_description_hint else R.string.feature_rules_ui_notes_hint))
                            },
                            isError = tooLong,
                            supportingText = if (tooLong) ({ Text(stringResource(R.string.feature_rules_ui_description_too_long)) }) else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = modifier,
                        )
                    }
                }
            }
        }
    }
}

/**
 * A payee condition's picker. As on Securo 0.24, payees another rule's condition already uses are
 * left out (each payee belongs to one rule), with a way to show them all again.
 */
@Composable
private fun PayeeConditionField(uiState: RuleEditorUiState, value: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val available = availablePayees(uiState.payees, uiState.assignedPayeeIds, value)
    val hidesSome = available.size < uiState.payees.size
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.xs)) {
        DropdownField(
            label = stringResource(R.string.feature_rules_ui_field_payee),
            selectedId = value.ifBlank { null },
            options = if (showAll) uiState.payees else available,
            onSelect = onSelect,
            modifier = Modifier.fillMaxWidth(),
        )
        if (hidesSome || showAll) {
            val hint = when {
                showAll -> R.string.feature_rules_ui_payees_showing_all
                available.isEmpty() -> R.string.feature_rules_ui_payees_all_assigned
                else -> R.string.feature_rules_ui_payees_hidden
            }
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { showAll = !showAll }) {
                Text(stringResource(if (showAll) R.string.feature_rules_ui_payees_hide_assigned else R.string.feature_rules_ui_payees_show_all))
            }
        }
    }
}
