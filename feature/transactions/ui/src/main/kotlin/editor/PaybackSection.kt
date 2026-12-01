package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.transactions.ui.R
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Securo 0.22's "Settle a group debt": the money coming in pays back members of a group. A group,
 * then each member who paid you back and how much, which settles what they owed.
 */
@Composable
internal fun PaybackSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    onAddGroup: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val errors = uiState.errors
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        SwitchRowCompat(
            title = stringResource(R.string.feature_transactions_ui_payback_title),
            body = stringResource(R.string.feature_transactions_ui_payback_body),
            checked = form.payback,
            onChange = { onFormChange(form.copy(payback = it)) },
        )
        if (form.payback) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAddGroup) { Text(stringResource(R.string.feature_transactions_ui_split_add_group)) }
            }
            if (uiState.splitGroups.isEmpty()) {
                Text(
                    stringResource(R.string.feature_transactions_ui_payback_no_groups),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                SheetSelectField(
                    label = stringResource(R.string.feature_transactions_ui_payback_group),
                    options = uiState.splitGroups.map { SheetOption(it.id, it.name) },
                    selectedId = form.paybackGroupId.orEmpty(),
                    onSelect = { id ->
                        if (id != form.paybackGroupId) onFormChange(
                            form.copy(paybackGroupId = id, paybackPayers = emptySet(), paybackAmounts = emptyMap())
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (TransactionFormError.PAYBACK_GROUP in errors) ErrorLine(R.string.feature_transactions_ui_payback_error_group)

            val group = uiState.splitGroups.firstOrNull { it.id == form.paybackGroupId }
            // Only the others can pay you back: you're the one being paid.
            val payers = group?.members?.filter { !it.isSelf }.orEmpty()
            if (group != null) {
                HorizontalDivider(Modifier.padding(vertical = dims.spacing.xs))
                Text(
                    stringResource(R.string.feature_transactions_ui_payback_who),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.fillMaxWidth()
                )
                payers.forEach { member ->
                    val checked = member.id in form.paybackPayers
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                    ) {
                        Row(
                            Modifier.weight(1f).toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { on -> onFormChange(form.copy(paybackPayers = if (on) form.paybackPayers + member.id else form.paybackPayers - member.id)) },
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
                        }
                        if (checked) {
                            PartField(
                                form.paybackAmounts[member.id].orEmpty(),
                                suffix = uiState.currency.orEmpty()
                            ) {
                                onFormChange(form.copy(paybackAmounts = form.paybackAmounts + (member.id to it)))
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = dims.spacing.xs))
                PaybackSummary(uiState)
                when {
                    TransactionFormError.PAYBACK_PAYERS in errors -> ErrorLine(R.string.feature_transactions_ui_payback_error_payers)
                    TransactionFormError.PAYBACK_AMOUNTS in errors -> ErrorLine(R.string.feature_transactions_ui_payback_error_amounts)
                }
            }
        }
    }
}

/** "Paid back: <total> of <amount>" so the user sees how much of the income the paybacks cover. */
@Composable
private fun PaybackSummary(uiState: TransactionEditorUiState) {
    val form = uiState.form
    if (form.paybackPayers.isEmpty()) return
    val locale = LocalLocale.current.platformLocale
    val hidden = LocalHideAmounts.current
    val currency = uiState.currency?.let(::CurrencyCode)
    val amount = parseAmount(form.amount)

    fun money(value: BigDecimal): String =
        if (hidden || currency == null) MASKED_AMOUNT else Money(
            value.setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency
        ).format(locale)

    val total = form.paybackPayers.sumOf { parseAmount(form.paybackAmounts[it].orEmpty()) ?: BigDecimal.ZERO }
    val text = amount?.let {
        stringResource(R.string.feature_transactions_ui_payback_total, money(total), money(it))
    } ?: return
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
