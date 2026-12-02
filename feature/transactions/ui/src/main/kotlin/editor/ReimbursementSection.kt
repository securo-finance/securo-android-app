package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementRole
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.feature.transactions.ui.signedNet
import java.math.BigDecimal

/**
 * Securo 0.24's "Reimbursements & refunds" on a saved row: what it counts as, and the way to link
 * what pays it back, or to link it as paying something back. A row is one side or the other, never
 * both; a view-only workspace sees the summary only.
 */
@Composable
internal fun ReimbursementSection(
    transaction: Transaction,
    canEdit: Boolean,
    onOpen: (asReimbursement: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val link = transaction.reimbursement
    val currency = transaction.amount.currency
    val summary = when (link?.role) {
        ReimbursementRole.ANCHOR -> link.net?.let {
            stringResource(R.string.feature_transactions_ui_reimbursement_section_net, signedNet(it, transaction.type, currency))
        } ?: stringResource(R.string.feature_transactions_ui_reimbursement_section_linked)
        ReimbursementRole.COUNTERPART -> stringResource(
            R.string.feature_transactions_ui_reimbursement_section_left,
            signedAmount(Money(link.unallocated?.abs() ?: BigDecimal.ZERO, currency), AmountSign.NONE),
        )
        null -> stringResource(R.string.feature_transactions_ui_reimbursement_section_empty)
    }
    SecuroCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            Text(stringResource(R.string.feature_transactions_ui_reimbursement_title), style = MaterialTheme.typography.titleSmall)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (canEdit && link?.role != ReimbursementRole.COUNTERPART) {
                OutlinedButton(onClick = { onOpen(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(
                            if (link?.role == ReimbursementRole.ANCHOR) {
                                R.string.feature_transactions_ui_reimbursement_manage
                            } else {
                                R.string.feature_transactions_ui_reimbursement_add
                            },
                        ),
                    )
                }
            }
            if (canEdit && link?.role != ReimbursementRole.ANCHOR) {
                OutlinedButton(onClick = { onOpen(true) }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(
                            if (link?.role == ReimbursementRole.COUNTERPART) {
                                R.string.feature_transactions_ui_reimbursement_manage
                            } else {
                                R.string.feature_transactions_ui_reimbursement_link_as
                            },
                        ),
                    )
                }
            }
        }
    }
}
