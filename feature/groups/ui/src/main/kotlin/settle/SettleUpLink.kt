package com.usesecuro.feature.groups.ui.settle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.component.SecuroSwitch
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.groups.ui.R
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A transaction on the phone a settlement can be linked to. */
@Immutable
internal data class LinkableTransaction(
    val id: String,
    val description: String,
    val date: LocalDate,
    val amount: Money,
    val isCredit: Boolean,
)

/** Synced, not a transfer: what Securo can link (a local-only row has no id there yet). */
internal fun List<Transaction>.toLinkable(): List<LinkableTransaction> =
    filter { it.syncState == SyncState.SYNCED && it.transfer == null }
        .take(MAX_LINKABLE)
        .map { LinkableTransaction(it.id, it.description, it.date, it.amount, it.type == TransactionType.CREDIT) }

/** The ones that fit: your credit when you are paid back, your debit when you pay; same currency. */
internal fun List<LinkableTransaction>.fitting(asReceiver: Boolean, currency: String): List<LinkableTransaction> =
    filter { it.isCredit == asReceiver && it.amount.currency.value == currency }

/**
 * Securo 0.23's "Link an existing transaction": the payment is already on your account (your debit,
 * or the money you were paid back with), so the settlement points at it instead of a new one.
 */
@Composable
internal fun LinkTransactionRows(
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    asReceiver: Boolean,
    candidates: List<LinkableTransaction>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    val dims = MaterialTheme.dims
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        LinkSwitch(on, onToggle, asReceiver)
        if (on) LinkPicker(candidates, selectedId, onSelect)
    }
}

@Composable
private fun LinkSwitch(on: Boolean, onToggle: (Boolean) -> Unit, asReceiver: Boolean) {
    val dims = MaterialTheme.dims
    Row(
        Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch, onValueChange = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.feature_groups_ui_link_existing), style = MaterialTheme.typography.bodyLarge)
            if (asReceiver) {
                Text(
                    stringResource(R.string.feature_groups_ui_link_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SecuroSwitch(modifier = Modifier.padding(start = dims.spacing.m), checked = on, onCheckedChange = null)
    }
}

@Composable
private fun LinkPicker(candidates: List<LinkableTransaction>, selectedId: String?, onSelect: (String) -> Unit) {
    if (candidates.isEmpty()) {
        Text(
            stringResource(R.string.feature_groups_ui_link_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    SheetSelectField(
        label = stringResource(R.string.feature_groups_ui_link_transaction),
        options = candidates.map {
            val amount = if (hide) MASKED_AMOUNT else it.amount.format(locale)
            SheetOption(it.id, "${it.description} · ${dates.format(it.date.toJavaLocalDate())} · $amount")
        },
        selectedId = selectedId.orEmpty(),
        onSelect = onSelect,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Enough to find a recent payment without a list nobody scrolls. */
private const val MAX_LINKABLE = 200

@PreviewLightDark
@Composable
private fun LinkTransactionRowsPreview() {
    SecuroTheme {
        Surface {
            Column {
                LinkTransactionRows(
                    on = true,
                    onToggle = {},
                    asReceiver = true,
                    candidates = listOf(
                        LinkableTransaction("t1", "Pix from Ana", LocalDate(2026, 11, 28), Money(BigDecimal("40.00"), CurrencyCode("BRL")), isCredit = true),
                    ),
                    selectedId = "t1",
                    onSelect = {},
                )
            }
        }
    }
}
