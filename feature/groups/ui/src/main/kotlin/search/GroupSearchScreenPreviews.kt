package com.usesecuro.feature.groups.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.SplitGroup

private val PreviewMatches = listOf(
    SplitGroup(
        id = "flat",
        name = "Flat on Elm Street",
        kind = GroupKind.SOCIAL,
        defaultCurrency = CurrencyCode("USD"),
        color = "#3B82F6",
        notes = null,
        isArchived = false,
        isOwner = true,
        members = listOf(
            GroupMember(id = "me", name = "Luis", email = null, isSelf = true, linkedUserId = null),
            GroupMember(
                id = "ana",
                name = "Ana",
                email = null,
                isSelf = false,
                linkedUserId = null
            ),
        ),
    ),
)

private const val PreviewGroupCount = 6

@PreviewLightDark
@Composable
private fun GroupSearchScreenResultsPreview() {
    SecuroTheme {
        GroupSearchScreen(
            query = "flat",
            results = GroupSearchResults(PreviewMatches, total = PreviewGroupCount),
            onQueryChange = {},
            onOpenGroup = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupSearchScreenNoMatchPreview() {
    SecuroTheme {
        GroupSearchScreen(
            query = "zzz",
            results = GroupSearchResults(emptyList(), total = PreviewGroupCount),
            onQueryChange = {},
            onOpenGroup = {},
            onBack = {},
        )
    }
}
