package com.usesecuro.feature.rules.ui.editor

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.form.SaveButton
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.repositoryapi.RulePreviewItem
import com.usesecuro.feature.rules.ui.R
import com.usesecuro.feature.rules.ui.messageRes
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate

@Composable
internal fun RuleEditorRoute(
    ruleId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    fromTransaction: RuleFromTransaction? = null,
    viewModel: RuleEditorViewModel = hiltViewModel<RuleEditorViewModel, RuleEditorViewModel.Factory>(
        key = listOfNotNull(
            ruleId ?: "new",
            fromTransaction?.hashCode()?.toString()
        ).joinToString("/"),
        creationCallback = { it.create(ruleId, fromTransaction) },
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
    RuleEditorScreen(
        uiState = uiState,
        actions = RuleEditorActions(
            onFormChange = { edited = true; viewModel.onFormChange(it) },
            onTogglePreview = viewModel::togglePreview,
            onLoadMorePreview = viewModel::loadMorePreview,
            onSave = viewModel::save,
            onDelete = viewModel::delete,
            onCreateCategory = viewModel::createCategory,
            onClearCreateError = viewModel::clearCreateError,
        ),
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

internal class RuleEditorActions(
    val onFormChange: (RuleForm) -> Unit = {},
    val onTogglePreview: () -> Unit = {},
    val onLoadMorePreview: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onCreateCategory: (actionIndex: Int, name: String) -> Unit = { _, _ -> },
    val onClearCreateError: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleEditorScreen(
    uiState: RuleEditorUiState,
    actions: RuleEditorActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_rules_ui_new_title else R.string.feature_rules_ui_edit_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            val form = uiState.form
            val onChange = actions.onFormChange
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = dims.layout.formMaxWidth).fillMaxSize().imePadding()
                        .verticalScroll(rememberScrollState()).padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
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
                    if (uiState.alreadyMatches) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                            Text(
                                stringResource(R.string.feature_rules_ui_already_matches),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(dims.spacing.m),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                        val autoFocus = rememberAutoFocus()
                        SecuroTextField(
                            value = form.name,
                            onValueChange = { onChange(form.copy(name = it)) },
                            label = { Text(stringResource(R.string.feature_rules_ui_name)) },
                            placeholder = { Text(stringResource(R.string.feature_rules_ui_name_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier.focusRequester(autoFocus).weight(1f),
                        )
                        SecuroTextField(
                            value = form.priority,
                            onValueChange = { text ->
                                if (text.isEmpty() || text == "-" || text.toIntOrNull() != null) onChange(
                                    form.copy(priority = text)
                                )
                            },
                            label = { Text(stringResource(R.string.feature_rules_ui_priority)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier.width(dims.component.priorityFieldWidth),
                            inputTransformation = NoLeadingZeros,
                        )
                    }
                    Text(
                        stringResource(R.string.feature_rules_ui_priority_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    ConditionsSection(uiState, onChange)
                    ActionsSection(uiState, onChange, actions)

                    ToggleRow(
                        R.string.feature_rules_ui_apply_existing,
                        form.applyToExisting
                    ) { onChange(form.copy(applyToExisting = it)) }
                    if (form.applyToExisting) {
                        ToggleRow(
                            R.string.feature_rules_ui_overwrite_categories,
                            form.overwriteExistingCategories
                        ) { onChange(form.copy(overwriteExistingCategories = it)) }
                    }

                    PreviewCard(uiState, actions)

                    if (LocalWorkspaceAccess.current.canWrite) {
                        SaveButton(
                            text = stringResource(R.string.feature_rules_ui_save),
                            missing = listOfNotNull(
                                stringResource(R.string.feature_rules_ui_name).takeIf { uiState.form.name.isBlank() },
                                stringResource(R.string.feature_rules_ui_conditions).takeIf { !uiState.conditionsReady },
                                stringResource(R.string.feature_rules_ui_actions).takeIf { !uiState.actionsReady },
                            ),
                            onSave = actions.onSave,
                            enabled = !uiState.isLoading && !uiState.isSaving,
                            modifier = Modifier.padding(top = dims.spacing.s),
                        )
                        if (!uiState.isNew) {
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
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_rules_ui_delete_title),
            confirmText = stringResource(R.string.feature_rules_ui_delete),
            onConfirm = {
                confirmDelete = false
                actions.onDelete()
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(R.string.feature_rules_ui_delete_body, uiState.form.name),
            dismissText = stringResource(R.string.feature_rules_ui_cancel),
            destructive = true,
        )
    }
}

@Composable
private fun ToggleRow(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null
        )
    }
}

/** The web's preview: counts over every match, then pages of them, newest first. */
@Composable
private fun PreviewCard(uiState: RuleEditorUiState, actions: RuleEditorActions) {
    val dims = MaterialTheme.dims
    val preview = uiState.preview
    val form = uiState.form
    val canPreview = !form.hasBlankCondition && form.conditions.isNotEmpty()
    SecuroCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(enabled = canPreview, onClick = actions.onTogglePreview)
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.mPlus),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        ) {
            Icon(
                Icons.Rounded.Visibility,
                contentDescription = null,
                modifier = Modifier.size(dims.icon.regular)
            )
            Text(
                stringResource(R.string.feature_rules_ui_preview),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            preview.matched?.let {
                Text(
                    pluralStringResource(R.plurals.feature_rules_ui_preview_matched, it, it),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (preview.isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null
            )
        }
        if (preview.isOpen) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                val matched = preview.matched
                when {
                    preview.failed -> Text(
                        stringResource(R.string.feature_rules_ui_preview_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )

                    matched == null || (preview.isLoading && preview.sample.isEmpty()) -> Row(
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            Modifier.size(dims.progress.small),
                            strokeWidth = dims.progress.stroke
                        )
                        Text(
                            stringResource(R.string.feature_rules_ui_loading),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    matched == 0 -> Text(
                        stringResource(R.string.feature_rules_ui_preview_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    else -> {
                        Text(
                            pluralStringResource(
                                R.plurals.feature_rules_ui_preview_summary,
                                matched,
                                matched,
                                preview.willChange
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!preview.willApply) {
                            Text(
                                stringResource(if (form.isActive) R.string.feature_rules_ui_preview_not_applied else R.string.feature_rules_ui_preview_inactive),
                                style = MaterialTheme.typography.bodySmall,
                                color = SecuroTheme.extendedColors.warning,
                            )
                        }
                        preview.sample.forEach { PreviewRow(it) }
                        if (preview.hasMore) {
                            TextButton(
                                onClick = actions.onLoadMorePreview,
                                enabled = !preview.isLoading,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    if (preview.isLoading) {
                                        stringResource(R.string.feature_rules_ui_loading)
                                    } else {
                                        val more =
                                            minOf(PREVIEW_PAGE_SIZE, matched - preview.sample.size)
                                        pluralStringResource(
                                            R.plurals.feature_rules_ui_preview_more,
                                            more,
                                            more
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRow(item: RulePreviewItem) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val uncategorized = stringResource(R.string.feature_rules_ui_uncategorized)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().padding(vertical = dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                item.description.ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.willChange) MaterialTheme.colorScheme.onSurface else muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            MoneyText(
                Money(item.amount, CurrencyCode(item.currency)),
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.willChange && item.isIncome) SecuroTheme.extendedColors.income else if (item.willChange) MaterialTheme.colorScheme.onSurface else muted,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                item.date.toJavaLocalDate().format(formatter) + " · ",
                style = MaterialTheme.typography.bodySmall,
                color = muted
            )
            Text(
                item.currentCategoryName ?: uncategorized,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (item.willChange) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.feature_rules_ui_becomes),
                    modifier = Modifier.size(dims.icon.extraSmall),
                    tint = muted
                )
                Text(
                    item.newCategoryName ?: uncategorized,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecuroTheme.extendedColors.income,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            } else {
                StatusBadge(
                    stringResource(R.string.feature_rules_ui_no_change),
                    MaterialTheme.colorScheme.onSurface,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
    }
}

/** Securo's preview pages hold 50 matches. */
private const val PREVIEW_PAGE_SIZE = 50
