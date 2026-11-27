package com.usesecuro.feature.budgets.ui

import com.usesecuro.core.ui.sheet.SheetTitle
import androidx.compose.material3.OutlinedButton
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.navigation3.runtime.NavKey
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.month.formatMonthYear
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.budgets.navigation.BudgetOutlookKey
import com.usesecuro.feature.budgets.navigation.BudgetSuggestionsKey
import com.usesecuro.core.ui.sheet.SheetAction

/** How many earlier months "Copy from a previous month" offers as sources. */
private const val COPY_SOURCE_MONTHS = 12

/** What the Budgets menu does: open a screen, copy a month's budgets in or forward, clear the message. */
@Immutable
internal class BudgetsMenuActions(
    val onNavigate: (NavKey) -> Unit = {},
    val onCopyToNextMonth: (adjustment: String, overwrite: Boolean) -> Unit = { _, _ -> },
    val onCopyFromMonth: (source: LocalDate, adjustment: String, overwrite: Boolean) -> Unit = { _, _, _ -> },
    val onDismissCopied: () -> Unit = {},
)

/** The budgets' actions, at the end of the "Budgets" heading: a sheet with suggestions, copying (writers) and the outlook. */
@Composable
internal fun BudgetsMenu(
    uiState: BudgetsUiState,
    actions: BudgetsMenuActions,
    asButton: Boolean = false
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var copyingNext by rememberSaveable { mutableStateOf(false) }
    var pickingSource by rememberSaveable { mutableStateOf(false) }
    // The picked source, as an ISO month (LocalDate isn't saveable on its own); non-null shows the dialog.
    var copyFromMonth by rememberSaveable { mutableStateOf<String?>(null) }
    val month = uiState.month.toString()
    val canWrite = LocalWorkspaceAccess.current.canWrite
    if (asButton) {
        // Wide windows (two columns of budgets): a labelled secondary button instead of the icon.
        OutlinedButton(onClick = { open = true }) {
            Text(stringResource(R.string.feature_budgets_ui_options))
        }
    } else {
        // No button padding: the icon's edge lines up with the list's below, like the heading's text.
        Icon(
            Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.feature_budgets_ui_more),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = { open = true }),
        )
    }
    if (open) {
        SecuroBottomSheet(onDismiss = { open = false }) {
            SheetTitle(stringResource(R.string.feature_budgets_ui_options))
            Column(Modifier.padding(bottom = MaterialTheme.dims.spacing.l)) {
                if (canWrite) {
                    SheetAction(
                        Icons.Rounded.AutoAwesome,
                        stringResource(R.string.feature_budgets_ui_suggest),
                        onClick = {
                            open = false
                            actions.onNavigate(BudgetSuggestionsKey(month))
                        },
                    )
                    SheetAction(
                        Icons.Rounded.ContentCopy,
                        stringResource(R.string.feature_budgets_ui_copy_next),
                        onClick = {
                            open = false
                            copyingNext = true
                        },
                    )
                    SheetAction(
                        Icons.Rounded.ContentCopy,
                        stringResource(R.string.feature_budgets_ui_copy_from),
                        onClick = {
                            open = false
                            pickingSource = true
                        },
                    )
                }
                SheetAction(
                    Icons.Rounded.Insights,
                    stringResource(R.string.feature_budgets_ui_outlook),
                    onClick = {
                        open = false
                        actions.onNavigate(BudgetOutlookKey(month))
                    },
                )
            }
        }
    }
    if (pickingSource) {
        SourceMonthSheet(
            shownMonth = uiState.month,
            onPick = {
                pickingSource = false
                copyFromMonth = it.toString()
            },
            onDismiss = { pickingSource = false },
        )
    }
    if (copyingNext) {
        val locale = LocalLocale.current.platformLocale
        CopyMonthDialog(
            title = stringResource(
                R.string.feature_budgets_ui_copy_title,
                formatMonthYear(uiState.month.plus(DatePeriod(months = 1)), locale)
            ),
            onConfirm = { adjustment, overwrite ->
                copyingNext = false
                actions.onCopyToNextMonth(adjustment, overwrite)
            },
            onDismiss = { copyingNext = false },
        )
    }
    copyFromMonth?.let { iso ->
        val source = LocalDate.parse(iso)
        val locale = LocalLocale.current.platformLocale
        CopyMonthDialog(
            title = stringResource(
                R.string.feature_budgets_ui_copy_from_title,
                formatMonthYear(source, locale)
            ),
            onConfirm = { adjustment, overwrite ->
                copyFromMonth = null
                actions.onCopyFromMonth(source, adjustment, overwrite)
            },
            onDismiss = { copyFromMonth = null },
        )
    }
}

/** Picks which earlier month to copy budgets from: the [COPY_SOURCE_MONTHS] months before [shownMonth]. */
@Composable
private fun SourceMonthSheet(
    shownMonth: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    val months = remember(shownMonth) {
        (1..COPY_SOURCE_MONTHS).map { shownMonth.minus(DatePeriod(months = it)) }
    }
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(stringResource(R.string.feature_budgets_ui_copy_from))
        Column(Modifier.padding(bottom = MaterialTheme.dims.spacing.l)) {
            months.forEach { source ->
                SheetAction(
                    Icons.Rounded.ContentCopy,
                    formatMonthYear(source, locale),
                    onClick = { onPick(source) },
                )
            }
        }
    }
}

/** Securo's month copy: budgets from one month into another, optionally changed by a percentage. */
@Composable
private fun CopyMonthDialog(
    title: String,
    onConfirm: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    var adjustment by rememberSaveable { mutableStateOf("") }
    var overwrite by rememberSaveable { mutableStateOf(false) }
    SecuroAlertDialog(
        title = title,
        confirmText = stringResource(R.string.feature_budgets_ui_copy_confirm),
        onConfirm = { onConfirm(adjustment, overwrite) },
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            SecuroTextField(
                value = adjustment,
                onValueChange = { adjustment = it },
                label = { Text(stringResource(R.string.feature_budgets_ui_copy_adjust)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
                inputTransformation = NoLeadingZeros,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.feature_budgets_ui_copy_overwrite),
                    modifier = Modifier.weight(1f)
                )
                SecuroSwitch(checked = overwrite, onCheckedChange = { overwrite = it })
            }
        }
    }
}

/** "3 budgets copied" (or "no budgets to copy" for an empty source), once. */
@Composable
internal fun CopiedMessage(
    copied: Int?,
    snackbarHostState: SnackbarHostState,
    onShown: () -> Unit
) {
    val text = when {
        copied == null -> null
        copied == 0 -> stringResource(R.string.feature_budgets_ui_copy_none)
        else -> pluralStringResource(R.plurals.feature_budgets_ui_copied, copied, copied)
    }
    LaunchedEffect(text) {
        if (text != null) {
            snackbarHostState.showSnackbar(text)
            onShown()
        }
    }
}
