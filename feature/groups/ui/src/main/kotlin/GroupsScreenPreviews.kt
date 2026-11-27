package com.usesecuro.feature.groups.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.SplitGroup

private val PreviewMembers = listOf(
    GroupMember(id = "me", name = "Luis", email = null, isSelf = true, linkedUserId = null),
    GroupMember(
        id = "ana",
        name = "Ana",
        email = "ana@example.com",
        isSelf = false,
        linkedUserId = null
    ),
    GroupMember(id = "marco", name = "Marco", email = null, isSelf = false, linkedUserId = null),
)

private val PreviewGroups = listOf(
    SplitGroup(
        id = "flat",
        name = "Flat on Elm Street",
        kind = GroupKind.SOCIAL,
        defaultCurrency = CurrencyCode("USD"),
        color = "#3B82F6",
        notes = null,
        isArchived = false,
        isOwner = true,
        members = PreviewMembers,
    ),
    SplitGroup(
        id = "lisbon",
        name = "Lisbon trip",
        kind = GroupKind.PROJECT,
        defaultCurrency = CurrencyCode("EUR"),
        color = "#F97316",
        notes = "Summer 2026",
        isArchived = true,
        isOwner = true,
        members = PreviewMembers.take(2),
    ),
    SplitGroup(
        id = "studio",
        name = "Design studio",
        kind = GroupKind.COST_CENTER,
        defaultCurrency = CurrencyCode("USD"),
        color = "#10B981",
        notes = null,
        isArchived = false,
        isOwner = false,
        members = PreviewMembers,
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun GroupsLoadedPreview() {
    SecuroTheme {
        GroupsScreen(
            uiState = GroupsUiState(filter = GroupFilter.ALL, groups = PreviewGroups),
            onSelectFilter = {},
            onRefresh = {},
            onDismissError = {},
            onNavigate = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupsEmptyPreview() {
    SecuroTheme {
        GroupsScreen(
            uiState = GroupsUiState(groups = emptyList()),
            onSelectFilter = {},
            onRefresh = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupsLoadingPreview() {
    SecuroTheme {
        GroupsScreen(
            uiState = GroupsUiState(),
            onSelectFilter = {},
            onRefresh = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupsErrorPreview() {
    SecuroTheme {
        GroupsScreen(
            uiState = GroupsUiState(groups = PreviewGroups.take(1), error = GroupsError.OFFLINE),
            onSelectFilter = {},
            onRefresh = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}
