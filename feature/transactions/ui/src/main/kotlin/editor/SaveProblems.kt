package com.usesecuro.feature.transactions.ui.editor

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.transactions.ui.R

/**
 * The field (or section) each error is on, in form order and once each: what "Check: …" above
 * Save names. A mistake in a folded or far section is otherwise only red text out of sight.
 */
internal fun Set<TransactionFormError>.problemFields(): List<ProblemField> {
    val fields = mapTo(mutableSetOf()) { it.field }
    return ProblemField.entries.filter { it in fields }
}

/** In the order the form shows them. */
internal enum class ProblemField(@param:StringRes val label: Int) {
    DESCRIPTION(R.string.feature_transactions_ui_description),
    AMOUNT(R.string.feature_transactions_ui_amount),
    ACCOUNT(R.string.feature_transactions_ui_account),
    TO_ACCOUNT(R.string.feature_transactions_ui_to_account),
    AMOUNT_RECEIVED(R.string.feature_transactions_ui_amount_received),
    CATEGORIES(R.string.feature_transactions_ui_category_split),
    CONVERSION(R.string.feature_transactions_ui_converted_amount),
    FEE(R.string.feature_transactions_ui_fee_amount),
    INSTALLMENTS(R.string.feature_transactions_ui_installments),
    RECURRING(R.string.feature_transactions_ui_badge_recurring),
    SPLIT(R.string.feature_transactions_ui_split_title),
    PAYBACK(R.string.feature_transactions_ui_payback_title),
}

private val TransactionFormError.field: ProblemField
    get() = when (this) {
        TransactionFormError.INVALID_AMOUNT -> ProblemField.AMOUNT
        TransactionFormError.DESCRIPTION_REQUIRED -> ProblemField.DESCRIPTION
        TransactionFormError.ACCOUNT_REQUIRED -> ProblemField.ACCOUNT
        TransactionFormError.TO_ACCOUNT_INVALID -> ProblemField.TO_ACCOUNT
        TransactionFormError.INVALID_INSTALLMENTS -> ProblemField.INSTALLMENTS
        TransactionFormError.RECURRING_END_BEFORE_DATE -> ProblemField.RECURRING
        TransactionFormError.INVALID_FEE -> ProblemField.FEE
        TransactionFormError.INVALID_CONVERSION -> ProblemField.CONVERSION
        TransactionFormError.INVALID_AMOUNT_RECEIVED -> ProblemField.AMOUNT_RECEIVED
        TransactionFormError.SPLIT_GROUP,
        TransactionFormError.SPLIT_MEMBERS,
        TransactionFormError.SPLIT_AMOUNTS,
        TransactionFormError.SPLIT_PERCENT -> ProblemField.SPLIT
        TransactionFormError.CATEGORY_LINES -> ProblemField.CATEGORIES
        TransactionFormError.PAYBACK_GROUP,
        TransactionFormError.PAYBACK_PAYERS,
        TransactionFormError.PAYBACK_AMOUNTS -> ProblemField.PAYBACK
    }

/**
 * "Check: Amount, Account" right above Save after a tap that didn't save: the reason shows where
 * the eye and thumb already are, as the other forms' "Still needed". It leaves with the errors
 * (editing the form clears them), keeping the last text while it shrinks away.
 */
@Composable
internal fun SaveProblems(errors: Set<TransactionFormError>, primaryCurrency: String?) {
    val fields = errors.problemFields()
    val labels = fields.map { field ->
        if (field == ProblemField.CONVERSION) {
            stringResource(field.label, primaryCurrency.orEmpty())
        } else {
            stringResource(field.label)
        }
    }
    var shown by remember { mutableStateOf("") }
    if (labels.isNotEmpty()) shown = labels.joinToString(", ")
    val dims = MaterialTheme.dims
    AnimatedVisibility(labels.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Text(
            stringResource(R.string.feature_transactions_ui_save_check, shown),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth()
                .contentWidth()
                .padding(start = dims.spacing.l, end = dims.spacing.l, top = dims.spacing.m)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
