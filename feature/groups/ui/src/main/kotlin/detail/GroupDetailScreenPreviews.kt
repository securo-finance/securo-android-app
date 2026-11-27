package com.usesecuro.feature.groups.ui.detail

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.groups.repositoryapi.BalanceLine
import com.usesecuro.feature.groups.repositoryapi.GroupBalances
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.GroupTransaction
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.Settlement
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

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

private val PreviewBalances = GroupBalances(
    selfMemberId = "me",
    lines = listOf(
        BalanceLine(
            memberId = "ana",
            amount = Money(BigDecimal("84.50"), Usd),
            amountInDefault = Money(BigDecimal("84.50"), Usd)
        ),
        BalanceLine(
            memberId = "marco",
            amount = Money(BigDecimal("-32.10"), Usd),
            amountInDefault = Money(BigDecimal("-32.10"), Usd)
        ),
    ),
)

private val PreviewCategories = mapOf(
    "groceries" to Category(
        id = "groceries",
        name = "Groceries",
        icon = "shopping-cart",
        color = "#22C55E",
        groupId = null,
        isSystem = true,
        isHidden = false,
        treatAsTransfer = false,
        isIgnored = false,
    ),
    "utilities" to Category(
        id = "utilities",
        name = "Utilities",
        icon = "zap",
        color = "#F59E0B",
        groupId = null,
        isSystem = true,
        isHidden = false,
        treatAsTransfer = false,
        isIgnored = false,
    ),
)

private val PreviewTransactions = listOf(
    GroupTransaction(
        id = "t1",
        date = LocalDate(2026, 9, 28),
        description = "Whole Foods",
        amount = Money(BigDecimal("126.40"), Usd),
        isIncome = false,
        categoryId = "groceries",
        splitCount = 3
    ),
    GroupTransaction(
        id = "t2",
        date = LocalDate(2026, 9, 15),
        description = "Electricity bill",
        amount = Money(BigDecimal("94.20"), Usd),
        isIncome = false,
        categoryId = "utilities",
        splitCount = 3
    ),
    GroupTransaction(
        id = "t3",
        date = LocalDate(2026, 8, 30),
        description = "Trader Joe's",
        amount = Money(BigDecimal("78.15"), Usd),
        isIncome = false,
        categoryId = "groceries",
        splitCount = 2
    ),
    GroupTransaction(
        id = "t4",
        date = LocalDate(2026, 7, 12),
        description = "Internet",
        amount = Money(BigDecimal("60.00"), Usd),
        isIncome = false,
        categoryId = null,
        splitCount = 3
    ),
)

private val PreviewSettlements = listOf(
    Settlement(
        id = "s1",
        fromMemberId = "ana",
        toMemberId = "me",
        amount = Money(BigDecimal("50.00"), Usd),
        date = LocalDate(2026, 9, 20),
        notes = "Venmo",
        transactionId = null
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun GroupDetailLoadedPreview() {
    SecuroTheme {
        GroupDetailScreen(
            uiState = GroupDetailUiState(
                isLoading = false,
                group = PreviewGroup,
                balances = PreviewBalances,
                transactions = PreviewTransactions,
                settlements = PreviewSettlements,
                categories = PreviewCategories,
            ),
            actions = GroupDetailActions(),
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupDetailSharedPreview() {
    SecuroTheme {
        GroupDetailScreen(
            uiState = GroupDetailUiState(
                isLoading = false,
                group = PreviewGroup.copy(
                    isOwner = false,
                    members = PreviewGroup.members.map { it.copy(isSelf = it.id == "ana") }),
                balances = PreviewBalances.copy(selfMemberId = "ana"),
                transactions = emptyList(),
                settlements = emptyList(),
            ),
            actions = GroupDetailActions(),
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupDetailOfflinePreview() {
    SecuroTheme {
        GroupDetailScreen(
            uiState = GroupDetailUiState(
                isLoading = false,
                group = PreviewGroup,
                onlineFailed = true,
                error = GroupsError.OFFLINE
            ),
            actions = GroupDetailActions(),
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupDetailLoadingPreview() {
    SecuroTheme {
        GroupDetailScreen(
            uiState = GroupDetailUiState(),
            actions = GroupDetailActions(),
            onEdit = {},
            onBack = {},
        )
    }
}
