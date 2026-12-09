package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.sheet.SheetTitle
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.color.parseHexColor
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.reports.repositoryapi.AccountCollection

/**
 * The Reports top bar's account filter: "All accounts", an account's name, "3 accounts" or a
 * collection's name, after the filter glyph every filter in the app opens on (`Tune`); in the primary
 * color while it narrows the reports.
 */
@Composable
internal fun AccountFilterButton(
    filter: ReportFilter,
    accounts: List<FilterAccount>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = when (filter) {
        ReportFilter.All -> stringResource(R.string.feature_reports_ui_filter_all)
        is ReportFilter.Collection -> filter.collection.name
        is ReportFilter.Accounts -> filter.ids.singleOrNull()
            ?.let { id -> accounts.firstOrNull { it.id == id }?.name }
            ?: pluralStringResource(
                R.plurals.feature_reports_ui_filter_accounts,
                filter.ids.size,
                filter.ids.size
            )
    }
    val dims = MaterialTheme.dims
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (filter == ReportFilter.All) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier.widthIn(max = dims.layout.topBarFilterMaxWidth),
    ) {
        Icon(
            Icons.Rounded.Tune,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize)
        )
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The account filter's sheet: every account, a Securo collection, or a checklist of accounts
 * (open ones, then closed ones). Picking a collection clears the checked accounts and checking an
 * account leaves the collection; [onApply] gets the collection's id or the checked accounts.
 */
@Composable
internal fun ReportFilterSheet(
    choices: FilterChoices,
    filter: ReportFilter,
    onApply: (collectionId: String?, accountIds: Set<String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var collectionId by rememberSaveable { mutableStateOf((filter as? ReportFilter.Collection)?.collection?.id) }
    var checked by rememberSaveable {
        mutableStateOf(
            (filter as? ReportFilter.Accounts)?.ids?.toList().orEmpty()
        )
    }
    // Offline the list can't be read, but the collection already chosen is still offered.
    val chosen = (filter as? ReportFilter.Collection)?.collection
    val collections =
        choices.collections?.takeIf { it.isNotEmpty() || chosen == null } ?: listOfNotNull(chosen)
    SecuroBottomSheet(onDismiss = onDismiss, modifier = modifier, expandedOnly = true) {
        ReportFilterChecklist(
            accounts = choices.accounts,
            collections = collections,
            collectionsUnavailable = choices.collections == null,
            collectionId = collectionId,
            checked = checked,
            onSelectAll = {
                collectionId = null
                checked = emptyList()
            },
            onSelectCollection = {
                collectionId = it
                checked = emptyList()
            },
            onToggle = { id, on ->
                collectionId = null
                checked = if (on) checked + id else checked - id
            },
            onApply = { onApply(collectionId, checked.toSet()) },
        )
    }
}

/** The sheet's content, apart so it can be previewed without the sheet. */
@Composable
internal fun ColumnScope.ReportFilterChecklist(
    accounts: List<FilterAccount>,
    collections: List<AccountCollection>,
    collectionsUnavailable: Boolean,
    collectionId: String?,
    checked: List<String>,
    onSelectAll: () -> Unit,
    onSelectCollection: (String) -> Unit,
    onToggle: (id: String, checked: Boolean) -> Unit,
    onApply: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val (open, closed) = accounts.partition { !it.isClosed }
    Column(
        Modifier
            .weight(1f, fill = false)
            .navigationBarsPadding()
            .padding(bottom = dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        SheetTitle(
            stringResource(R.string.feature_reports_ui_filter_title),
            supportingText = stringResource(R.string.feature_reports_ui_filter_hint),
        )
        LazyColumn(Modifier.weight(1f, fill = false)) {
            item(key = ReportFilterSheetItem.ALL.key) {
                ChoiceRow(
                    title = stringResource(R.string.feature_reports_ui_filter_all),
                    selected = collectionId == null && checked.isEmpty(),
                    onClick = onSelectAll,
                )
            }
            if (collections.isNotEmpty() || collectionsUnavailable) {
                item(key = ReportFilterSheetItem.COLLECTIONS_HEADING.key) { Heading(R.string.feature_reports_ui_filter_collections) }
            }
            if (collectionsUnavailable) {
                item(key = ReportFilterSheetItem.COLLECTIONS_OFFLINE.key) { Note(R.string.feature_reports_ui_filter_collections_offline) }
            }
            items(collections, key = { "collection_${it.id}" }) { collection ->
                ChoiceRow(
                    title = collection.name,
                    details = collectionDetails(collection),
                    color = collection.color,
                    selected = collectionId == collection.id,
                    onClick = { onSelectCollection(collection.id) },
                )
            }
            if (open.isNotEmpty()) item(key = ReportFilterSheetItem.OPEN_HEADING.key) { Heading(R.string.feature_reports_ui_accounts) }
            items(open, key = { "account_${it.id}" }) { account ->
                AccountRow(account, account.id in checked, onToggle = { onToggle(account.id, it) })
            }
            if (closed.isNotEmpty()) item(key = ReportFilterSheetItem.CLOSED_HEADING.key) {
                Heading(
                    R.string.feature_reports_ui_filter_closed
                )
            }
            items(closed, key = { "account_${it.id}" }) { account ->
                AccountRow(account, account.id in checked, onToggle = { onToggle(account.id, it) })
            }
            item(key = ReportFilterSheetItem.NET_WORTH_NOTE.key) { Note(R.string.feature_reports_ui_filter_net_worth_note) }
        }
        Button(
            onClick = onApply,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dims.spacing.xl),
        ) { Text(stringResource(R.string.feature_reports_ui_apply)) }
    }
}

@Composable
@ReadOnlyComposable
private fun collectionDetails(collection: AccountCollection): String = listOfNotNull(
    collection.accountIds.size.takeIf { it > 0 }
        ?.let { pluralStringResource(R.plurals.feature_reports_ui_filter_accounts, it, it) },
    collection.walletIds.size.takeIf { it > 0 }
        ?.let { pluralStringResource(R.plurals.feature_reports_ui_filter_wallets, it, it) },
).joinToString(" · ")

@Composable
private fun Heading(text: Int) {
    val dims = MaterialTheme.dims
    Text(
        stringResource(text),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(
                start = dims.spacing.xl,
                end = dims.spacing.xl,
                top = dims.spacing.m,
                bottom = dims.spacing.xs
            )
            .semantics { heading() },
    )
}

@Composable
private fun Note(text: Int) {
    val dims = MaterialTheme.dims
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s),
    )
}

@Composable
private fun ChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    details: String? = null,
    color: String? = null
) {
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(
                start = dims.spacing.s,
                end = dims.spacing.xl,
                top = dims.spacing.xs,
                bottom = dims.spacing.xs
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            modifier = Modifier.padding(dims.spacing.m)
        )
        parseHexColor(color)?.let { dot ->
            Box(
                Modifier
                    .size(dims.icon.extraSmall)
                    .background(dot, CircleShape),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!details.isNullOrEmpty()) {
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AccountRow(account: FilterAccount, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle)
            .padding(
                start = dims.spacing.s,
                end = dims.spacing.xl,
                top = dims.spacing.xs,
                bottom = dims.spacing.xs
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.padding(dims.spacing.m)
        )
        Text(
            account.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

/** This file's fixed list rows, by key. */
private enum class ReportFilterSheetItem(val key: String) {
    ALL("all"),
    COLLECTIONS_HEADING("collections_heading"),
    COLLECTIONS_OFFLINE("collections_offline"),
    OPEN_HEADING("open_heading"),
    CLOSED_HEADING("closed_heading"),
    NET_WORTH_NOTE("net_worth_note"),
}
