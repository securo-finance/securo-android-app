package com.usesecuro.feature.groups.ui.settle

import androidx.compose.runtime.LaunchedEffect
import com.usesecuro.core.ui.form.SaveButton
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.account.AccountPicker
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.groups.repositoryapi.SettlementDraft
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.groups.ui.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import com.usesecuro.feature.groups.ui.detail.SettleStart

/**
 * The web's "Settle up" form: who paid whom, how much and when. When you are the payer it can also record
 * the payment as a transaction on one of your accounts.
 */
@Composable
internal fun SettleUpForm(
    group: SplitGroup,
    start: SettleStart,
    currencies: List<String>,
    accounts: List<AccountOption>,
    linkable: List<LinkableTransaction>,
    saving: Boolean,
    onSave: (SettlementDraft) -> Unit,
    modifier: Modifier = Modifier,
    /** Whether anything differs from how the form opened, for the screen's discard guard. */
    onEditedChange: (Boolean) -> Unit = {},
) {
    val dims = MaterialTheme.dims
    var from by rememberSaveable { mutableStateOf(start.fromMemberId) }
    var to by rememberSaveable { mutableStateOf(start.toMemberId) }
    var amount by rememberSaveable { mutableStateOf(start.amount?.toFieldText().orEmpty()) }
    var currency by rememberSaveable { mutableStateOf(start.currency) }
    val today = rememberSaveable { java.time.LocalDate.now().toKotlinLocalDate().toString() }
    var date by rememberSaveable { mutableStateOf(today) }
    var notes by rememberSaveable { mutableStateOf("") }
    var record by rememberSaveable { mutableStateOf(false) }
    var accountId by rememberSaveable { mutableStateOf<String?>(null) }
    var link by rememberSaveable { mutableStateOf(false) }
    var linkedId by rememberSaveable { mutableStateOf<String?>(null) }
    var calculator by rememberSaveable { mutableStateOf(false) }
    val value = parseAmount(amount)?.takeIf { it.signum() > 0 }
    val youPay = from != null && from == group.self?.id
    // Paid back: the money you received can be linked (Securo 0.23).
    val youReceive = to != null && to == group.self?.id
    val linking = link && (youPay || youReceive)
    val candidates = linkable.fitting(asReceiver = youReceive, currency = currency)
    val linked = linkedId?.takeIf { id -> candidates.any { it.id == id } }
    val valid =
        from != null && to != null && from != to && value != null && (!record || !youPay || accountId != null) &&
            (!linking || linked != null)
    val edited = from != start.fromMemberId || to != start.toMemberId ||
        amount != start.amount?.toFieldText().orEmpty() || currency != start.currency || date != today ||
        notes.isNotEmpty() || record || accountId != null || link || linkedId != null
    LaunchedEffect(edited) { onEditedChange(edited) }
    val members = group.members.map { DropdownOption(it.id, it.name) }

    Column(
        modifier.verticalScroll(rememberScrollState()).imePadding().padding(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        DropdownField(
            label = stringResource(R.string.feature_groups_ui_from),
            selectedId = from,
            options = members,
            onSelect = { from = it },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownField(
            label = stringResource(R.string.feature_groups_ui_to),
            selectedId = to,
            options = members,
            onSelect = { to = it },
            isError = from != null && from == to,
            supportingText = if (from != null && from == to) ({ Text(stringResource(R.string.feature_groups_ui_error_same_member)) }) else null,
            modifier = Modifier.fillMaxWidth(),
        )
        val autoFocus = rememberAutoFocus()
        SecuroTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text(stringResource(R.string.feature_groups_ui_amount)) },
            suffix = { Text(currency) },
            trailingIcon = { CalculatorButton(onClick = { calculator = true }) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
            inputTransformation = AmountInput,
        )
        if (currencies.size > 1) {
            DropdownField(
                label = stringResource(R.string.feature_groups_ui_currency),
                selectedId = currency,
                options = currencies.map { DropdownOption(it, it) },
                onSelect = { currency = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        DatePickerField(
            label = stringResource(R.string.feature_groups_ui_date),
            value = LocalDate.parse(date),
            onChange = { date = it.toString() },
            modifier = Modifier.fillMaxWidth()
        )
        SecuroTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.feature_groups_ui_notes_optional)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        if (youPay && accounts.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().toggleable(
                    value = record,
                    role = Role.Switch,
                    onValueChange = {
                        record = it
                        if (it) link = false
                    }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_groups_ui_record_payment),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        stringResource(R.string.feature_groups_ui_record_payment_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SecuroSwitch(
                    modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                    checked = record,
                    onCheckedChange = null
                )
            }
            if (record && !linking) {
                AccountPicker(
                    label = stringResource(R.string.feature_groups_ui_account),
                    selectedId = accountId,
                    options = accounts,
                    onSelect = { accountId = it.id },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (youPay || youReceive) {
            LinkTransactionRows(
                on = link,
                onToggle = { on ->
                    link = on
                    // One or the other: a new transaction, or the one already there.
                    if (on) record = false
                },
                asReceiver = youReceive,
                candidates = candidates,
                selectedId = linked,
                onSelect = { linkedId = it },
            )
        }
        SaveButton(
            text = stringResource(R.string.feature_groups_ui_save_settlement),
            missing = listOfNotNull(
                stringResource(R.string.feature_groups_ui_from).takeIf { from == null },
                stringResource(R.string.feature_groups_ui_to).takeIf { to == null },
                stringResource(R.string.feature_groups_ui_amount).takeIf { value == null },
                stringResource(R.string.feature_groups_ui_account).takeIf { record && youPay && accountId == null },
                stringResource(R.string.feature_groups_ui_link_transaction).takeIf { linking && linked == null },
            ),
            onSave = {
                if (valid) {
                    onSave(
                        SettlementDraft(
                            fromMemberId = from!!,
                            toMemberId = to!!,
                            amount = value,
                            currency = CurrencyCode(currency),
                            date = LocalDate.parse(date),
                            notes = notes,
                            accountId = accountId.takeIf { record && youPay && !linking },
                            linkedTransactionId = linked.takeIf { linking },
                            linkAsReceiver = youReceive,
                        ),
                    )
                }
            },
            // The same person on both sides is shown at "Paid to".
            enabled = !saving && !(from != null && from == to),
        )
    }
    if (calculator) {
        CalculatorSheet(
            initial = parseAmount(amount),
            onResult = {
                calculator = false
                amount = it.abs().toFieldText()
            },
            onDismiss = { calculator = false },
        )
    }
}
