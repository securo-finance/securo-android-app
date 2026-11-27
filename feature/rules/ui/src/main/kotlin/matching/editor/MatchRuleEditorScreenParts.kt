package com.usesecuro.feature.rules.ui.matching.editor

import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes
import com.usesecuro.feature.rules.ui.R

/** The web's numbered steps. */
@Composable
internal fun Step(index: Int, title: Int, hint: Int?, content: @Composable () -> Unit) {
    val dims = MaterialTheme.dims
    Surface(
        shape = RoundedCornerShape(dims.corner.largePlus),
        border = BorderStroke(dims.border.thin, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Column {
                Text(
                    stringResource(
                        R.string.feature_rules_ui_match_step_numbered,
                        index,
                        stringResource(title)
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() })
                hint?.let {
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

@Composable
internal fun Label(title: Int, hint: Int?) {
    val dims = MaterialTheme.dims
    Column(Modifier.padding(top = dims.spacing.xs)) {
        Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
        hint?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun Warning(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = SecuroTheme.extendedColors.warning
    )
}

@Composable
internal fun TriggerOption(trigger: String, selected: Boolean, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    val (title, hint) = when (trigger) {
        "money_arrives" -> R.string.feature_rules_ui_match_trigger_money to R.string.feature_rules_ui_match_trigger_money_hint
        "invoice_issued" -> R.string.feature_rules_ui_match_trigger_invoice to R.string.feature_rules_ui_match_trigger_invoice_hint
        else -> R.string.feature_rules_ui_match_trigger_both to R.string.feature_rules_ui_match_trigger_both_hint
    }
    Surface(
        shape = RoundedCornerShape(dims.corner.mediumLarge),
        border = BorderStroke(
            dims.border.thin,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = dims.spacing.s, vertical = dims.spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                modifier = Modifier.padding(dims.spacing.s)
            )
            Column {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun Toggle(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = dims.spacing.xxs),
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

@Composable
internal fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    text: Int,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    label: Boolean = false
) {
    SecuroTextField(
        value = value,
        onValueChange = { typed ->
            onChange(
                typed.replace(',', '.').filter { it.isDigit() || (decimal && it == '.') })
        },
        label = if (label) ({ Text(stringResource(text)) }) else null,
        placeholder = if (label) null else ({ Text(stringResource(text)) }),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
        inputTransformation = NoLeadingZeros,
    )
}

@Composable
internal fun TextWords(value: String, onChange: (String) -> Unit, placeholder: Int) {
    SecuroTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(stringResource(placeholder)) },
        singleLine = true,
        // Statement text as typed: no autocorrect.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Transfers and recurring bills compare against one amount; invoices also take parts, sets and withholding. */
@Composable
internal fun AmountMatch(node: String, form: MatchForm, onFormChange: (MatchForm) -> Unit) {
    val dims = MaterialTheme.dims
    val all = listOf(
        "exact" to R.string.feature_rules_ui_match_amount_exact,
        "partial" to R.string.feature_rules_ui_match_amount_partial,
        "set" to R.string.feature_rules_ui_match_amount_set,
        "tolerance" to R.string.feature_rules_ui_match_amount_tolerance,
        "ratio" to R.string.feature_rules_ui_match_amount_ratio,
    )
    val offered = if (node == MatchingNodes.INVOICE) all else all.filter {
        it.first in setOf(
            "exact",
            "tolerance"
        ) || it.first == form.amountMatch
    }
    DropdownField(
        label = stringResource(R.string.feature_rules_ui_match_amount_match),
        selectedId = form.amountMatch,
        options = offered.map { DropdownOption(it.first, stringResource(it.second)) },
        onSelect = { onFormChange(form.copy(amountMatch = it)) },
        modifier = Modifier.fillMaxWidth(),
        supportingText = {
            Text(stringResource(if (node == MatchingNodes.TRANSFER) R.string.feature_rules_ui_match_amount_match_hint_transfer else R.string.feature_rules_ui_match_amount_match_hint))
        },
    )
    when (form.amountMatch) {
        "tolerance" -> NumberField(
            form.percent,
            { onFormChange(form.copy(percent = it)) },
            R.string.feature_rules_ui_match_percent,
            decimal = true,
            label = true,
            modifier = Modifier.fillMaxWidth()
        )

        "partial" -> Hint(R.string.feature_rules_ui_match_amount_partial_hint)
        "set" -> {
            Hint(R.string.feature_rules_ui_match_amount_set_hint)
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                NumberField(
                    form.maxInvoices,
                    { onFormChange(form.copy(maxInvoices = it)) },
                    R.string.feature_rules_ui_match_set_max,
                    label = true,
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    form.fee,
                    { onFormChange(form.copy(fee = it)) },
                    R.string.feature_rules_ui_match_set_fee,
                    decimal = true,
                    label = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Hint(R.string.feature_rules_ui_match_set_fee_hint)
        }

        "ratio" -> Hint(R.string.feature_rules_ui_match_amount_ratio_hint)
    }
}

@Composable
internal fun Hint(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
