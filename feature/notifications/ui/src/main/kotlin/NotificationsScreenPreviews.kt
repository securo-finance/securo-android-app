package com.usesecuro.feature.notifications.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationDetails
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val usd = CurrencyCode("USD")
private const val PREVIEW_NOW = 1_795_000_000_000L
private const val HOUR = 3_600_000L

private val previewNotifications = listOf(
    AppNotification(
        id = "1",
        details = NotificationDetails.BudgetThreshold(
            name = "Groceries",
            threshold = 80,
            spent = Money(BigDecimal("90.00"), usd),
            limit = Money(BigDecimal("100.00"), usd),
        ),
        notifiedAtEpochMillis = PREVIEW_NOW - HOUR,
        isRead = false,
        isResolved = false,
    ),
    AppNotification(
        id = "2",
        details = NotificationDetails.ConnectionError(name = "Nubank", rateLimited = false),
        notifiedAtEpochMillis = PREVIEW_NOW - 3 * HOUR,
        isRead = false,
        isResolved = false,
    ),
    AppNotification(
        id = "3",
        details = NotificationDetails.GroupExpense(
            groupId = "g1",
            group = "Lisbon trip",
            actor = "Ana",
            expense = NotificationDetails.SharedExpense("Dinner", Money(BigDecimal("34.50"), usd), changed = false),
            count = null,
        ),
        notifiedAtEpochMillis = PREVIEW_NOW - 26 * HOUR,
        isRead = true,
        isResolved = false,
    ),
    AppNotification(
        id = "4",
        details = NotificationDetails.RecurringFailed(name = "Rent", date = LocalDate(2026, 11, 1)),
        notifiedAtEpochMillis = PREVIEW_NOW - 72 * HOUR,
        isRead = true,
        isResolved = true,
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun NotificationsPreview() {
    SecuroTheme {
        NotificationsScreen(
            uiState = NotificationsUiState(notifications = previewNotifications),
            onAction = {},
            onOpen = {},
            onBack = {},
            onOpenSettings = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun NotificationsHiddenAmountsPreview() {
    SecuroTheme {
        CompositionLocalProvider(LocalHideAmounts provides true) {
            NotificationsScreen(
                uiState = NotificationsUiState(notifications = previewNotifications),
                onAction = {},
                onOpen = {},
                onBack = {},
            onOpenSettings = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun NotificationsEmptyPreview() {
    SecuroTheme {
        NotificationsScreen(
            uiState = NotificationsUiState(notifications = emptyList()),
            onAction = {},
            onOpen = {},
            onBack = {},
            onOpenSettings = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun NotificationsLoadingPreview() {
    SecuroTheme {
        NotificationsScreen(uiState = NotificationsUiState(), onAction = {}, onOpen = {}, onBack = {}, onOpenSettings = {})
    }
}
