package com.usesecuro.feature.reports.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.foundation.layout.padding
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.reports.repositoryapi.AccountCollection

private val PreviewAccounts = listOf(
    FilterAccount("a1", "Nubank", isClosed = false),
    FilterAccount("a2", "Itaú savings", isClosed = false),
    FilterAccount("a3", "Visa Platinum", isClosed = false),
    FilterAccount("a4", "Old checking", isClosed = true),
)

private val PreviewCollections = listOf(
    AccountCollection("c1", "Business", "#6366F1", setOf("a1", "a3"), emptySet()),
    AccountCollection("c2", "Long-term", "#10B981", setOf("a2"), setOf("w1", "w2")),
)

@PreviewLightDark
@Composable
private fun AccountFilterButtonPreview() {
    SecuroTheme {
        Surface {
            Column(Modifier.padding(MaterialTheme.dims.spacing.l), verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
                AccountFilterButton(ReportFilter.All, PreviewAccounts, onClick = {})
                AccountFilterButton(ReportFilter.Accounts(setOf("a1")), PreviewAccounts, onClick = {})
                AccountFilterButton(ReportFilter.Accounts(setOf("a1", "a2", "a3")), PreviewAccounts, onClick = {})
                AccountFilterButton(ReportFilter.Collection(PreviewCollections.last()), PreviewAccounts, onClick = {})
            }
        }
    }
}

@Composable
private fun PreviewChecklist(collectionId: String?, checked: List<String>, collectionsUnavailable: Boolean = false) {
    SecuroTheme {
        Surface {
            Column {
                ReportFilterChecklist(
                    accounts = PreviewAccounts,
                    collections = if (collectionsUnavailable) emptyList() else PreviewCollections,
                    collectionsUnavailable = collectionsUnavailable,
                    collectionId = collectionId,
                    checked = checked,
                    onSelectAll = {},
                    onSelectCollection = {},
                    onToggle = { _, _ -> },
                    onApply = {},
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ReportFilterChecklistCollectionPreview() {
    PreviewChecklist(collectionId = "c2", checked = emptyList())
}

/** Offline: the collections can't be read; two accounts checked. */
@PreviewLightDark
@Composable
private fun ReportFilterChecklistAccountsPreview() {
    PreviewChecklist(collectionId = null, checked = listOf("a1", "a4"), collectionsUnavailable = true)
}
