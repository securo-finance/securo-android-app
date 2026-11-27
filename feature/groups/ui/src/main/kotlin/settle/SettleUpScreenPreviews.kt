package com.usesecuro.feature.groups.ui.settle

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.groups.ui.detail.SettleStart

private val Usd = CurrencyCode("USD")

private val PreviewGroup = SplitGroup(
    id = "flat",
    name = "Flat on Elm Street",
    kind = GroupKind.SOCIAL,
    defaultCurrency = Usd,
    color = "#3B82F6",
    notes = "Rent, utilities and groceries",
    isArchived = false,
    isOwner = true,
    members = listOf(
        GroupMember(id = "me", name = "Luis", email = null, isSelf = true, linkedUserId = null),
        GroupMember(
            id = "ana",
            name = "Ana",
            email = "ana@example.com",
            isSelf = false,
            linkedUserId = null
        ),
        GroupMember(
            id = "marco",
            name = "Marco",
            email = null,
            isSelf = false,
            linkedUserId = null
        ),
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun SettleUpPreview() {
    SecuroTheme {
        SettleUpScreen(
            uiState = SettleUpUiState(
                isLoading = false,
                group = PreviewGroup,
                currencies = listOf("USD")
            ),
            start = SettleStart(PreviewGroup.members.first().id, null, null, "USD"),
            onSave = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SettleUpErrorPreview() {
    SecuroTheme {
        SettleUpScreen(
            uiState = SettleUpUiState(
                isLoading = false,
                group = PreviewGroup,
                currencies = listOf("USD"),
                error = GroupsError.OFFLINE
            ),
            start = SettleStart(null, null, null, "USD"),
            onSave = {},
            onBack = {},
        )
    }
}
