package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.ui.R
import kotlinx.datetime.LocalDate

/** Picks the frequency (and an optional end date) for a recurring bill made from a transaction. */
@Composable
internal fun MakeRecurringDialog(
    onConfirm: (RecurringFrequency, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    val dims = MaterialTheme.dims
    var frequency by rememberSaveable { mutableStateOf(RecurringFrequency.MONTHLY) }
    var endIso by rememberSaveable { mutableStateOf<String?>(null) }
    val endDate = endIso?.let(LocalDate::parse)
    SecuroAlertDialog(
        title = stringResource(R.string.feature_transactions_ui_make_recurring),
        confirmText = stringResource(R.string.feature_transactions_ui_make_recurring_confirm),
        onConfirm = { onConfirm(frequency, endDate) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_transactions_ui_cancel),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            DropdownField(
                label = stringResource(R.string.feature_transactions_ui_repeats),
                selectedId = frequency.name,
                options = RecurringFrequency.entries.map {
                    DropdownOption(it.name, stringResource(it.labelRes))
                },
                onSelect = { frequency = RecurringFrequency.valueOf(it) },
                modifier = Modifier.fillMaxWidth(),
            )
            DatePickerField(
                label = stringResource(R.string.feature_transactions_ui_repeat_until),
                value = endDate,
                onChange = { endIso = it.toString() },
                onClear = { endIso = null },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** For an installment series, asks which installments a save or delete should change. */
@Composable
internal fun ScopeDialog(
    isDelete: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (SeriesScope) -> Unit
) {
    val dims = MaterialTheme.dims
    var scope by rememberSaveable { mutableStateOf(SeriesScope.THIS) }
    SecuroAlertDialog(
        title = stringResource(if (isDelete) R.string.feature_transactions_ui_scope_delete_title else R.string.feature_transactions_ui_scope_title),
        confirmText = stringResource(if (isDelete) R.string.feature_transactions_ui_delete else R.string.feature_transactions_ui_save),
        onConfirm = { onConfirm(scope) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_transactions_ui_cancel),
        destructive = isDelete,
        content = {
            Column(Modifier.selectableGroup()) {
                SeriesScope.entries.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = scope == option,
                                role = Role.RadioButton,
                                onClick = { scope = option })
                            .padding(vertical = dims.spacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = scope == option, onClick = null)
                        Text(
                            stringResource(option.labelRes),
                            modifier = Modifier.padding(start = dims.spacing.m)
                        )
                    }
                }
            }
        },
    )
}
