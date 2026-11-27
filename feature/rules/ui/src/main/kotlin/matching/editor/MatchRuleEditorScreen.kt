package com.usesecuro.feature.rules.ui.matching.editor

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.SaveButton
import androidx.compose.ui.platform.LocalLocale
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes
import com.usesecuro.feature.rules.ui.R
import com.usesecuro.feature.rules.ui.matching.AccountTypes
import com.usesecuro.feature.rules.ui.matching.accountTypeRes
import com.usesecuro.feature.rules.ui.matching.ruleName
import com.usesecuro.feature.rules.ui.matching.setTitleRes
import com.usesecuro.feature.rules.ui.messageRes

@Composable
internal fun MatchRuleEditorRoute(
    node: String,
    ruleId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MatchRuleEditorViewModel = hiltViewModel<MatchRuleEditorViewModel, MatchRuleEditorViewModel.Factory>(
        key = "$node:${ruleId ?: "new"}",
        creationCallback = { it.create(node, ruleId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) {
        if (uiState.isDone) currentOnDone()
    }
    MatchRuleEditorScreen(
        uiState,
        { edited = true; viewModel.onFormChange(it) },
        viewModel::save,
        viewModel::restore,
        viewModel::delete,
        { discard.leave(edited, onBack) },
        modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MatchRuleEditorScreen(
    uiState: MatchEditorUiState,
    onFormChange: (MatchForm) -> Unit,
    onSave: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = uiState.rule?.let { ruleName(it) }
                    ?: stringResource(R.string.feature_rules_ui_match_new),
                onBack = onBack,
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            val form = uiState.form
            val isTransfer = uiState.node == MatchingNodes.TRANSFER
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = dims.layout.formMaxWidth).fillMaxSize().imePadding()
                        .verticalScroll(rememberScrollState()).padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    uiState.node.setTitleRes?.let {
                        Text(
                            stringResource(it),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    val error =
                        uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
                    if (error != null) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Text(
                                error,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(dims.spacing.m)
                            )
                        }
                    }

                    Step(index = 1, title = R.string.feature_rules_ui_match_step_what, null) {
                        if (uiState.isNew) {
                            val autoFocus = rememberAutoFocus()
                            SecuroTextField(
                                value = form.name,
                                onValueChange = { onFormChange(form.copy(name = it)) },
                                label = { Text(stringResource(R.string.feature_rules_ui_name)) },
                                placeholder = { Text(stringResource(R.string.feature_rules_ui_match_name_hint)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
                            )
                        }
                        if (!isTransfer) {
                            Label(
                                R.string.feature_rules_ui_match_trigger,
                                R.string.feature_rules_ui_match_trigger_hint
                            )
                            Column(
                                Modifier.selectableGroup(),
                                verticalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
                            ) {
                                // "When an invoice is issued" means nothing for a bill you expect, unless a rule already says so.
                                listOf("money_arrives", "invoice_issued", "both")
                                    .filter { it != "invoice_issued" || uiState.node == MatchingNodes.INVOICE || form.trigger == it }
                                    .forEach { trigger ->
                                        TriggerOption(
                                            trigger,
                                            selected = form.trigger == trigger
                                        ) { onFormChange(form.copy(trigger = trigger)) }
                                    }
                            }
                        }
                        Label(
                            R.string.feature_rules_ui_match_outcome,
                            R.string.feature_rules_ui_match_outcome_hint
                        )
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf(
                                OUTCOME_LINK to R.string.feature_rules_ui_match_outcome_link,
                                OUTCOME_SUGGEST to R.string.feature_rules_ui_match_outcome_suggest
                            ).forEachIndexed { index, (value, label) ->
                                SegmentedButton(
                                    selected = form.outcome == value,
                                    onClick = { onFormChange(form.copy(outcome = value)) },
                                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                                ) { SegmentedLabel(stringResource(label)) }
                            }
                        }
                        if (form.unsafeLink) Warning(R.string.feature_rules_ui_match_unsafe_link)
                    }

                    Step(
                        index = 2,
                        title = R.string.feature_rules_ui_match_step_which,
                        R.string.feature_rules_ui_match_step_which_hint
                    ) {
                        MultiSelectField(
                            label = stringResource(R.string.feature_rules_ui_match_accounts),
                            anyText = stringResource(R.string.feature_rules_ui_match_any_account),
                            options = uiState.accounts,
                            selected = form.accounts,
                            onChange = { onFormChange(form.copy(accounts = it)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        MultiSelectField(
                            label = stringResource(R.string.feature_rules_ui_match_payees),
                            anyText = stringResource(R.string.feature_rules_ui_match_any_payee),
                            options = uiState.payees,
                            selected = form.payees,
                            onChange = { onFormChange(form.copy(payees = it)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        DropdownField(
                            label = stringResource(R.string.feature_rules_ui_match_direction),
                            selectedId = form.direction,
                            options = listOf(
                                DropdownOption(
                                    "any",
                                    stringResource(R.string.feature_rules_ui_match_direction_any)
                                ),
                                DropdownOption(
                                    "credit",
                                    stringResource(R.string.feature_rules_ui_match_direction_in)
                                ),
                                DropdownOption(
                                    "debit",
                                    stringResource(R.string.feature_rules_ui_match_direction_out)
                                ),
                            ),
                            onSelect = { onFormChange(form.copy(direction = it)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SecuroTextField(
                            value = form.currencies,
                            onValueChange = { onFormChange(form.copy(currencies = it.uppercase())) },
                            label = { Text(stringResource(R.string.feature_rules_ui_match_currencies)) },
                            placeholder = { Text(stringResource(R.string.feature_rules_ui_match_currencies_hint)) },
                            isError = !form.currenciesValid,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                autoCorrectEnabled = false
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Toggle(
                            R.string.feature_rules_ui_match_foreign_only,
                            form.foreignOnly
                        ) { onFormChange(form.copy(foreignOnly = it)) }
                        Label(
                            R.string.feature_rules_ui_match_amount_band,
                            R.string.feature_rules_ui_match_amount_band_hint
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                            NumberField(
                                form.amountMin,
                                { onFormChange(form.copy(amountMin = it)) },
                                R.string.feature_rules_ui_match_no_minimum,
                                decimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumberField(
                                form.amountMax,
                                { onFormChange(form.copy(amountMax = it)) },
                                R.string.feature_rules_ui_match_no_maximum,
                                decimal = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Label(
                            R.string.feature_rules_ui_match_text,
                            R.string.feature_rules_ui_match_text_hint
                        )
                        TextWords(
                            form.textContains,
                            { onFormChange(form.copy(textContains = it)) },
                            R.string.feature_rules_ui_match_text_contains
                        )
                        TextWords(
                            form.textExcludes,
                            { onFormChange(form.copy(textExcludes = it)) },
                            R.string.feature_rules_ui_match_text_excludes
                        )
                    }

                    Step(
                        index = 3,
                        title = R.string.feature_rules_ui_match_step_match,
                        if (isTransfer) R.string.feature_rules_ui_match_step_match_hint_transfer else R.string.feature_rules_ui_match_step_match_hint
                    ) {
                        if (isTransfer) {
                            Label(
                                R.string.feature_rules_ui_match_transfer_signals,
                                R.string.feature_rules_ui_match_transfer_signals_hint
                            )
                            Toggle(
                                R.string.feature_rules_ui_match_cond_account_named,
                                form.accountNamed
                            ) { onFormChange(form.copy(accountNamed = it)) }
                            Toggle(
                                R.string.feature_rules_ui_match_cond_closest_date,
                                form.closestDate
                            ) { onFormChange(form.copy(closestDate = it)) }
                            Toggle(
                                R.string.feature_rules_ui_match_cond_unique_candidate,
                                form.uniqueCandidate
                            ) { onFormChange(form.copy(uniqueCandidate = it)) }
                            Text(
                                stringResource(R.string.feature_rules_ui_match_account_types),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            val locale = LocalLocale.current.platformLocale
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                                AccountTypes.forEach { type ->
                                    val on = type in form.accountTypes
                                    FilterChip(
                                        selected = on,
                                        onClick = { onFormChange(form.copy(accountTypes = if (on) form.accountTypes - type else form.accountTypes + type)) },
                                        // Lowercase for the rule's summary sentence; a chip starts with a capital.
                                        label = {
                                            Text(stringResource(accountTypeRes(type)).replaceFirstChar {
                                                it.titlecase(
                                                    locale
                                                )
                                            })
                                        },
                                    )
                                }
                            }
                        } else {
                            DropdownField(
                                label = stringResource(R.string.feature_rules_ui_match_counterparty),
                                selectedId = form.counterparty,
                                options = listOf(
                                    DropdownOption(
                                        "any",
                                        stringResource(R.string.feature_rules_ui_match_counterparty_any)
                                    ),
                                    DropdownOption(
                                        "same_payee",
                                        stringResource(R.string.feature_rules_ui_match_counterparty_same)
                                    ),
                                ),
                                onSelect = { onFormChange(form.copy(counterparty = it)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Toggle(
                                R.string.feature_rules_ui_match_cond_unique_candidate,
                                form.uniqueCandidate
                            ) { onFormChange(form.copy(uniqueCandidate = it)) }
                        }
                        AmountMatch(uiState.node, form, onFormChange)
                        Label(
                            R.string.feature_rules_ui_match_window,
                            if (isTransfer) R.string.feature_rules_ui_match_window_hint_transfer else R.string.feature_rules_ui_match_window_hint
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                            NumberField(
                                form.beforeDays,
                                { onFormChange(form.copy(beforeDays = it)) },
                                R.string.feature_rules_ui_match_before_days,
                                label = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumberField(
                                form.afterDays,
                                { onFormChange(form.copy(afterDays = it)) },
                                R.string.feature_rules_ui_match_after_days,
                                label = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SecuroTextField(
                            value = form.similarity,
                            onValueChange = {
                                onFormChange(
                                    form.copy(
                                        similarity = it.replace(
                                            ',',
                                            '.'
                                        )
                                    )
                                )
                            },
                            label = { Text(stringResource(R.string.feature_rules_ui_match_similarity)) },
                            placeholder = { Text(stringResource(R.string.feature_rules_ui_match_similarity_off)) },
                            supportingText = { Text(stringResource(R.string.feature_rules_ui_match_similarity_hint)) },
                            isError = !form.similarityValid,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                            inputTransformation = NoLeadingZeros,
                        )
                    }

                    if (LocalWorkspaceAccess.current.canWrite) {
                        SaveButton(
                            text = stringResource(R.string.feature_rules_ui_save),
                            missing = listOfNotNull(
                                stringResource(R.string.feature_rules_ui_name).takeIf { uiState.nameMissing },
                            ),
                            onSave = onSave,
                            // Other problems are shown at their fields; only a missing name is said here.
                            enabled = uiState.canSave || (uiState.nameMissing && uiState.form.isValid(
                                creating = false
                            ) &&
                                    !uiState.isLoading && !uiState.isSaving),
                            modifier = Modifier.padding(top = dims.spacing.s),
                        )
                        val rule = uiState.rule
                        if (rule != null && rule.customised && rule.isShipped) {
                            OutlinedButton(
                                onClick = onRestore,
                                enabled = !uiState.isSaving,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.feature_rules_ui_match_restore))
                            }
                        }
                        if (rule != null) {
                            OutlinedButton(
                                onClick = { confirmDelete = true },
                                enabled = !uiState.isSaving,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.feature_rules_ui_delete)) }
                        }
                    } else {
                        ReadOnlyNotice()
                    }
                }
            }
        }
    }
    val rule = uiState.rule
    if (confirmDelete && rule != null) {
        MatchDeleteDialog(ruleName(rule), onConfirm = {
            confirmDelete = false
            onDelete()
        }, onDismiss = { confirmDelete = false })
    }
}

@Composable
internal fun MatchDeleteDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SecuroAlertDialog(
        title = stringResource(R.string.feature_rules_ui_match_delete_title),
        confirmText = stringResource(R.string.feature_rules_ui_delete),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        text = stringResource(R.string.feature_rules_ui_match_delete_body, name),
        dismissText = stringResource(R.string.feature_rules_ui_cancel),
        destructive = true,
    )
}
