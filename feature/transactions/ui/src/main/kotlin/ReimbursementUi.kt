package com.usesecuro.feature.transactions.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementRole
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import java.math.BigDecimal

/**
 * An amount a reimbursement link leaves, signed the way the list signs [type]'s amounts: the other
 * direction once it's paid back more than in full, no sign at zero. Masked in privacy mode.
 */
@Composable
internal fun signedNet(net: BigDecimal, type: TransactionType, currency: CurrencyCode): String {
    val sign = when {
        net.signum() == 0 -> AmountSign.NONE
        (type == TransactionType.CREDIT) == (net.signum() > 0) -> AmountSign.IN
        else -> AmountSign.OUT
    }
    return signedAmount(Money(net.abs(), currency), sign)
}

/**
 * Under a linked row's amount, as on the web: what an expense paid back nets to ("Net −$100.00"),
 * or what is left of a payment that pays back only part ("$50.00 not linked"). Nothing otherwise.
 */
@Composable
internal fun ReimbursementNote(transaction: Transaction, modifier: Modifier = Modifier) {
    val link = transaction.reimbursement ?: return
    val currency = transaction.amount.currency
    val text = when {
        link.role == ReimbursementRole.ANCHOR && link.net != null ->
            stringResource(R.string.feature_transactions_ui_reimbursement_row_net, signedNet(link.net!!, transaction.type, currency))
        link.role == ReimbursementRole.COUNTERPART && !link.isFullyLinked -> stringResource(
            R.string.feature_transactions_ui_reimbursement_row_left,
            signedAmount(Money(link.unallocated?.abs() ?: BigDecimal.ZERO, currency), AmountSign.NONE),
        )
        else -> return
    }
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** Securo's refusals of a link (`reimbursement_service.py`), in the user's language; `null` for anything else. */
internal fun reimbursementErrorRes(detail: String?): Int? = when (detail?.trim()?.removeSuffix(".")) {
    "A transfer cannot be linked as a reimbursement" -> R.string.feature_transactions_ui_reimbursement_error_transfer
    "A transaction left out of reports cannot be linked as a reimbursement" -> R.string.feature_transactions_ui_reimbursement_error_excluded
    "This transaction cannot be linked as a reimbursement" -> R.string.feature_transactions_ui_reimbursement_error_not_linkable
    "A transaction with no amount cannot be linked as a reimbursement" -> R.string.feature_transactions_ui_reimbursement_error_no_amount
    "A transaction in an ignored or transfer category cannot be linked as a reimbursement" ->
        R.string.feature_transactions_ui_reimbursement_error_category
    "A transaction split among people cannot be linked as a reimbursement" -> R.string.feature_transactions_ui_reimbursement_error_group_split
    "A reimbursement cannot have reimbursements of its own",
    "A transaction with reimbursements of its own cannot be a reimbursement" -> R.string.feature_transactions_ui_reimbursement_error_chain
    "A reimbursement must go in the opposite direction" -> R.string.feature_transactions_ui_reimbursement_error_direction
    "A reimbursement cannot be allocated beyond its amount" -> R.string.feature_transactions_ui_reimbursement_error_beyond_amount
    "The amount cannot be less than what is allocated out of it" -> R.string.feature_transactions_ui_reimbursement_error_shrink
    "Unlink the reimbursements before changing the direction" -> R.string.feature_transactions_ui_reimbursement_error_unlink_first_direction
    "Unlink the reimbursements before splitting among people" ->
        R.string.feature_transactions_ui_reimbursement_error_unlink_first_group_split
    else -> null
}
