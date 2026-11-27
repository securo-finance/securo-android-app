package com.usesecuro.feature.categories.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.feature.categories.ui.R

/**
 * Confirms deleting a category. Unused (or on a server that can't count), a plain confirmation;
 * in use, what Securo still files under it and the category that takes it all over.
 */
@Composable
internal fun CategoryDeleteDialog(
    name: String,
    check: DeleteCheck,
    onSelectTarget: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val usage = check.usage
    if (usage == null || usage.isEmpty) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_categories_ui_delete_title),
            confirmText = stringResource(R.string.feature_categories_ui_delete),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            modifier = modifier,
            text = stringResource(if (usage == null) R.string.feature_categories_ui_delete_body else R.string.feature_categories_ui_delete_unused_body, name),
            dismissText = stringResource(R.string.feature_categories_ui_cancel),
            destructive = true,
        )
        return
    }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_categories_ui_delete_title),
        confirmText = stringResource(R.string.feature_categories_ui_delete_and_move),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        modifier = modifier,
        dismissText = stringResource(R.string.feature_categories_ui_cancel),
        destructive = true,
        confirmEnabled = check.canConfirm,
    ) {
        val dims = MaterialTheme.dims
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            Text(stringResource(R.string.feature_categories_ui_delete_in_use_body, name))
            listOf(
                R.string.feature_categories_ui_usage_transactions to usage.transactions,
                R.string.feature_categories_ui_usage_budgets to usage.budgets,
                R.string.feature_categories_ui_usage_recurring to usage.recurring,
                R.string.feature_categories_ui_usage_rules to usage.rules.size,
            ).filter { (_, count) -> count > 0 }.forEach { (label, count) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(count.toString(), style = MaterialTheme.typography.titleSmall)
                }
            }
            CategoryPicker(
                selectedId = check.moveTo,
                options = check.targets,
                onSelect = { onSelectTarget(it.id) },
                label = stringResource(R.string.feature_categories_ui_delete_move_to),
                searchHint = stringResource(R.string.feature_categories_ui_delete_move_search),
                emptyText = stringResource(R.string.feature_categories_ui_delete_move_none),
                modifier = Modifier.fillMaxWidth().padding(top = dims.spacing.s),
            )
        }
    }
}
