package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.ui.R
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * "Split this transaction", like the web: a group, how to split it (equal, exact amounts or
 * percentages) and which members share it, with a part each for the last two.
 */
@Composable
internal fun SplitSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    onAddGroup: () -> Unit,
    onAddMember: (name: String, email: String?) -> Unit,
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val errors = uiState.errors
    var addingMember by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        // A switch like the form's others (Pending, Make recurring).
        SwitchRowCompat(
            title = stringResource(R.string.feature_transactions_ui_split_title),
            body = stringResource(R.string.feature_transactions_ui_split_body),
            checked = form.split,
            onChange = { onFormChange(form.copy(split = it)) },
        )
        if (form.split) {

            // The field below says "Group" already: only the action on this row.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAddGroup) { Text(stringResource(R.string.feature_transactions_ui_split_add_group)) }
            }
            if (uiState.splitGroups.isEmpty()) {
                Text(
                    stringResource(R.string.feature_transactions_ui_split_no_groups),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                SheetSelectField(
                    label = stringResource(R.string.feature_transactions_ui_split_group),
                    options = uiState.splitGroups.map { SheetOption(it.id, it.name) },
                    selectedId = form.splitGroupId.orEmpty(),
                    // Another group has other members: start over.
                    onSelect = { id ->
                        if (id != form.splitGroupId) onFormChange(
                            form.copy(
                                splitGroupId = id,
                                splitMembers = emptySet(),
                                splitAmounts = emptyMap(),
                                splitPercents = emptyMap()
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val noGroup = TransactionFormError.SPLIT_GROUP in errors
            if (noGroup) ErrorLine(R.string.feature_transactions_ui_split_error_group)
            DropdownField(
                label = stringResource(R.string.feature_transactions_ui_split_by),
                selectedId = form.splitMethod.name,
                options = SplitMethod.entries.map {
                    DropdownOption(
                        it.name,
                        stringResource(it.labelRes)
                    )
                },
                onSelect = { onFormChange(form.copy(splitMethod = SplitMethod.valueOf(it))) },
                modifier = Modifier.fillMaxWidth(),
            )

            val group = uiState.splitGroups.firstOrNull { it.id == form.splitGroupId }
            if (group != null) {
                HorizontalDivider(Modifier.padding(vertical = dims.spacing.xs))
                HeaderRow(
                    R.string.feature_transactions_ui_split_members,
                    R.string.feature_transactions_ui_split_add_member,
                    enabled = true,
                    onAction = { addingMember = true })
                group.members.forEach { member ->
                    val checked = member.id in form.splitMembers
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                    ) {
                        Row(
                            Modifier.weight(1f).toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { on -> onFormChange(form.copy(splitMembers = if (on) form.splitMembers + member.id else form.splitMembers - member.id)) },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(
                                member.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (member.isSelf) Text(
                                stringResource(R.string.feature_transactions_ui_split_you),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (checked && form.splitMethod == SplitMethod.EXACT) {
                            PartField(
                                form.splitAmounts[member.id].orEmpty(),
                                suffix = uiState.currency.orEmpty()
                            ) {
                                onFormChange(form.copy(splitAmounts = form.splitAmounts + (member.id to it)))
                            }
                        }
                        if (checked && form.splitMethod == SplitMethod.PERCENT) {
                            PartField(form.splitPercents[member.id].orEmpty(), suffix = "%") {
                                onFormChange(form.copy(splitPercents = form.splitPercents + (member.id to it)))
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = dims.spacing.xs))
                SplitSummary(uiState)
                when {
                    TransactionFormError.SPLIT_MEMBERS in errors -> ErrorLine(R.string.feature_transactions_ui_split_error_members)
                    TransactionFormError.SPLIT_AMOUNTS in errors -> ErrorLine(R.string.feature_transactions_ui_split_error_amounts)
                    TransactionFormError.SPLIT_PERCENT in errors -> ErrorLine(R.string.feature_transactions_ui_split_error_percent)
                }
                if (uiState.addMemberFailed) ErrorLine(R.string.feature_transactions_ui_split_add_member_failed)
            }
        }
    }
    if (addingMember) {
        AddMemberDialog(
            onAdd = { name, email ->
                addingMember = false
                onAddMember(name, email)
            },
            onDismiss = { addingMember = false },
        )
    }
}

/** "Each pays …" ("John pays …" for one person), or how much of the amount (or of 100%) the parts add up to. */
@Composable
private fun SplitSummary(uiState: TransactionEditorUiState) {
    val form = uiState.form
    val count = form.splitMembers.size
    if (count == 0) return
    val locale = LocalLocale.current.platformLocale
    val hidden = LocalHideAmounts.current
    val currency = uiState.currency?.let(::CurrencyCode)
    val amount =
        if (uiState.isRestricted) uiState.transaction?.amount?.amount else parseAmount(form.amount)

    fun money(value: BigDecimal): String =
        if (hidden || currency == null) MASKED_AMOUNT else Money(
            value.setScale(
                2,
                RoundingMode.HALF_EVEN
            ), currency
        ).format(locale)

    val text = when (form.splitMethod) {
        SplitMethod.EQUAL -> amount?.let {
            val share = money(it.divide(BigDecimal(count), 2, RoundingMode.HALF_EVEN))
            // One person: "John pays …", since "Each pays" read as if there were several.
            val only = if (count == 1) {
                uiState.splitGroups.firstOrNull { group -> group.id == form.splitGroupId }
                    ?.members?.firstOrNull { member -> member.id == form.splitMembers.first() }?.name
            } else {
                null
            }
            if (only != null) {
                stringResource(R.string.feature_transactions_ui_split_one, only, share)
            } else {
                stringResource(R.string.feature_transactions_ui_split_each, share)
            }
        }

        SplitMethod.EXACT -> {
            val assigned = form.splitMembers.sumOf {
                parseAmount(form.splitAmounts[it].orEmpty()) ?: BigDecimal.ZERO
            }
            amount?.let {
                stringResource(
                    R.string.feature_transactions_ui_split_assigned,
                    money(assigned),
                    money(it)
                )
            }
        }

        SplitMethod.PERCENT -> {
            val assigned = form.splitMembers.sumOf {
                parseDecimal(form.splitPercents[it].orEmpty()) ?: BigDecimal.ZERO
            }
            stringResource(
                R.string.feature_transactions_ui_split_assigned_percent,
                assigned.stripTrailingZeros().toPlainString()
            )
        }
    } ?: return
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun HeaderRow(title: Int, action: Int, enabled: Boolean, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAction, enabled = enabled) { Text(stringResource(action)) }
    }
}

@Composable
internal fun PartField(value: String, suffix: String, onChange: (String) -> Unit) {
    val dims = MaterialTheme.dims
    SecuroTextField(
        value = value,
        onValueChange = onChange,
        suffix = { Text(suffix) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.width(dims.component.splitPartWidth),
        inputTransformation = NoLeadingZeros,
    )
}

@Composable
internal fun ErrorLine(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error
    )
}

/** A new member for the chosen group (sent to Securo right away). */
@Composable
private fun AddMemberDialog(onAdd: (name: String, email: String?) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    val emailInvalid = email.isNotBlank() && !email.looksLikeEmail()
    SecuroAlertDialog(
        title = stringResource(R.string.feature_transactions_ui_split_add_member_title),
        confirmText = stringResource(R.string.feature_transactions_ui_split_add),
        onConfirm = { onAdd(name.trim(), email.ifBlank { null }) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_transactions_ui_cancel),
        // Tappable; a tap with something missing says what (the shared dialog's "Still needed").
        confirmEnabled = !emailInvalid,
        missing = listOfNotNull(stringResource(R.string.feature_transactions_ui_split_member_name).takeIf { name.isBlank() }),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                val autoFocus = rememberAutoFocus()
                SecuroTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.feature_transactions_ui_split_member_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
                )
                SecuroTextField(
                    value = email,
                    onValueChange = { email = it.trim() },
                    label = { Text(stringResource(R.string.feature_transactions_ui_split_member_email)) },
                    isError = emailInvalid,
                    supportingText = if (emailInvalid) ({ Text(stringResource(R.string.feature_transactions_ui_split_member_email_invalid)) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

/** A light check (Securo validates it too): something@domain.tld. */
private fun String.looksLikeEmail(): Boolean {
    val at = indexOf('@')
    return at > 0 && at == lastIndexOf('@') && substring(at + 1).let { domain ->
        '.' in domain && !domain.startsWith(
            '.'
        ) && !domain.endsWith('.')
    }
}

private val SplitMethod.labelRes: Int
    get() = when (this) {
        SplitMethod.EQUAL -> R.string.feature_transactions_ui_split_equal
        SplitMethod.EXACT -> R.string.feature_transactions_ui_split_exact
        SplitMethod.PERCENT -> R.string.feature_transactions_ui_split_percent
    }
