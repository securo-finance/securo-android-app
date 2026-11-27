package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.designsystem.component.SecuroCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.list.formatDate

/**
 * The recurring agreement it bills a period of (open it, or unlink it, confirmed), or "Make
 * recurring" for an issued invoice of ours that isn't in one. Nothing for the rest.
 */
@Composable
internal fun RecurringCard(
    invoice: Invoice,
    actions: InvoiceActions,
    working: DetailWork?,
    callbacks: DetailCallbacks,
    modifier: Modifier = Modifier
) {
    val scheduleId = invoice.scheduleId
    if (scheduleId == null && !actions.canMakeRecurring) return
    val dims = MaterialTheme.dims
    var confirmUnlink by rememberSaveable { mutableStateOf(false) }
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                stringResource(R.string.feature_invoices_ui_schedule),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (scheduleId == null) {
                Text(
                    stringResource(R.string.feature_invoices_ui_make_recurring_offer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = callbacks.onMakeRecurring, enabled = working == null) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_make_recurring)
                    )
                }
            } else {
                Text(
                    invoice.scheduleName ?: stringResource(R.string.feature_invoices_ui_schedule),
                    style = MaterialTheme.typography.bodyLarge
                )
                val start = invoice.periodStart
                val end = invoice.periodEnd
                if (start != null && end != null) {
                    Text(
                        stringResource(
                            R.string.feature_invoices_ui_schedule_period,
                            formatDate(start),
                            formatDate(end)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                    TextButton(onClick = { callbacks.onOpenSchedule(scheduleId) }) {
                        Text(
                            stringResource(R.string.feature_invoices_ui_schedule_open)
                        )
                    }
                    if (actions.canUnlinkSchedule) {
                        TextButton(
                            onClick = { confirmUnlink = true },
                            enabled = working == null
                        ) { Text(stringResource(R.string.feature_invoices_ui_schedule_unlink)) }
                    }
                }
            }
        }
    }
    if (confirmUnlink) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_schedule_unlink_title),
            text = stringResource(R.string.feature_invoices_ui_schedule_unlink_body),
            confirmText = stringResource(R.string.feature_invoices_ui_schedule_unlink),
            onConfirm = {
                confirmUnlink = false
                callbacks.onUnlinkSchedule()
            },
            onDismiss = { confirmUnlink = false },
        )
    }
}
