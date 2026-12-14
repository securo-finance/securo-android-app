package com.usesecuro.feature.settings.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.foundation.layout.Column
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.currency.display
import com.usesecuro.feature.onboarding.repositoryapi.CurrentSubscription
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceKind

/**
 * Preferences' groups of more than two settings, each on its own screen. The first screen is then a
 * short list that fits on one screen: a person finds a setting by its group's name and glyph
 * instead of scrolling past thirty rows, and each group's screen shows only what belongs together.
 * Groups of one or two settings (notifications, about) stay on the first screen: a screen for them
 * would be one more tap for nothing.
 */
enum class SettingsPage(@StringRes val title: Int, @StringRes val body: Int, val icon: ImageVector) {
    ACCOUNT(R.string.feature_settings_ui_section_account, R.string.feature_settings_ui_page_account_body, Icons.Rounded.AccountCircle),
    ORGANIZE(R.string.feature_settings_ui_section_organize, R.string.feature_settings_ui_page_organize_body, Icons.Rounded.Handyman),
    APPEARANCE(R.string.feature_settings_ui_section_appearance, R.string.feature_settings_ui_page_appearance_body, Icons.Rounded.Palette),
    PRIVACY(R.string.feature_settings_ui_section_privacy, R.string.feature_settings_ui_page_privacy_body, Icons.Rounded.PrivacyTip),
    SECURITY(R.string.feature_settings_ui_section_security, R.string.feature_settings_ui_page_security_body, Icons.Rounded.Lock),
    TRANSACTIONS(
        R.string.feature_settings_ui_section_transactions,
        R.string.feature_settings_ui_page_transactions_body,
        Icons.AutoMirrored.Rounded.ReceiptLong,
    ),
    DATA(R.string.feature_settings_ui_section_data, R.string.feature_settings_ui_page_data_body, Icons.Rounded.Storage),
}

/** The first screen's list of groups; Organize only when the workspace shows one of its screens. */
internal fun LazyListScope.settingsPages(showsOrganize: Boolean, onOpenPage: (SettingsPage) -> Unit) {
    SettingsPage.entries.filter { it != SettingsPage.ORGANIZE || showsOrganize }.forEach { page ->
        item(key = page.name) { SettingsPageRow(page) { onOpenPage(page) } }
    }
}

@Composable
private fun SettingsPageRow(page: SettingsPage, onClick: () -> Unit) {
    NavigationRow(
        icon = rememberVectorPainter(page.icon),
        title = stringResource(page.title),
        body = stringResource(page.body),
        onClick = onClick,
    )
}

/** What Preferences › Account and › Data open: a dialog, a screen, or a check of identity first. */
internal class SettingsRowActions(
    val onOpenWorkspaces: () -> Unit = {},
    val onOpenNotifications: () -> Unit = {},
    val onPickCurrency: () -> Unit = {},
    val onChangeServer: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onDeleteAccount: () -> Unit = {},
    /** Opens the store's own page for the subscription. */
    val onManageSubscription: (String) -> Unit = {},
    val onOpenBackups: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onAccountantExport: () -> Unit = {},
    val onClearCache: () -> Unit = {},
    /** "Keep data on this device": the months picked. */
    val onKeepData: (Int) -> Unit = {},
)

/** Preferences › Account: the workspace, the primary currency, the server, signing out. */
internal fun LazyListScope.accountSection(uiState: SettingsUiState, workspace: Workspace?, actions: SettingsRowActions) {
    item { WorkspaceRow(workspace, onClick = actions.onOpenWorkspaces) }
    if (uiState.notificationsAvailable) item { NotificationsRow(onClick = actions.onOpenNotifications) }
    item {
        val code = uiState.user?.primaryCurrency
        val currency = uiState.currencies.firstOrNull { it.code == code }
        ActionRow(
            R.string.feature_settings_ui_primary_currency,
            subtitle = when {
                currency != null -> listOf(currency.flag, currency.display()).filter { it.isNotEmpty() }.joinToString(" ")
                code != null -> code
                else -> stringResource(R.string.feature_settings_ui_primary_currency_offline)
            },
            // It needs the server: the current value and the list come from it.
            enabled = code != null && uiState.currencies.isNotEmpty() && !uiState.isWorking,
            onClick = actions.onPickCurrency,
        )
    }
    // On the hosted Securo sold in a store: what the store charges and where to manage it.
    uiState.subscription?.let { subscription -> subscriptionRow(subscription, uiState.serverHost, actions.onManageSubscription) }
    item { ActionRow(R.string.feature_settings_ui_change_server, onClick = actions.onChangeServer) }
    item { ActionRow(R.string.feature_settings_ui_sign_out, onClick = actions.onSignOut) }
    // Play's account deletion requirement. On the hosted Securo it is a request to the team; on a
    // server of one's own only its administrator deletes accounts.
    item {
        ActionRow(
            R.string.feature_settings_ui_delete_account,
            subtitle = stringResource(
                if (isHostedSecuro(uiState.serverHost)) {
                    R.string.feature_settings_ui_delete_account_hosted_subtitle
                } else {
                    R.string.feature_settings_ui_delete_account_subtitle
                },
            ),
            destructive = true,
            onClick = actions.onDeleteAccount,
        )
    }
}

/**
 * The subscription on the hosted Securo. The store keeps the payment, so the row tells what it
 * charges for and opens the store's own page; nothing is bought or cancelled in the app. A
 * subscription made on the website (or on another store account) is only named, with no link:
 * it is managed where it was made.
 */
private fun LazyListScope.subscriptionRow(
    subscription: CurrentSubscription,
    serverHost: String?,
    onManage: (String) -> Unit,
) {
    when (subscription) {
        is CurrentSubscription.Active -> item {
            if (!isHostedSecuro(serverHost)) return@item
            val held = subscription.subscription
            val plan = held.planName ?: stringResource(R.string.feature_settings_ui_subscription_plan_fallback)
            ActionRow(
                R.string.feature_settings_ui_subscription,
                subtitle = stringResource(
                    if (held.renews) R.string.feature_settings_ui_subscription_renews else R.string.feature_settings_ui_subscription_ends,
                    plan,
                ),
                onClick = { onManage(held.manageUrl) },
            )
        }
        CurrentSubscription.None -> item {
            if (!isHostedSecuro(serverHost)) return@item
            InfoRow(
                stringResource(R.string.feature_settings_ui_subscription),
                stringResource(R.string.feature_settings_ui_subscription_elsewhere),
            )
        }
        CurrentSubscription.Unknown -> Unit
    }
}

/** Preferences › Data: what stays on the phone, backups and exports, clearing the copy. */
internal fun LazyListScope.dataSection(uiState: SettingsUiState, workspace: Workspace?, actions: SettingsRowActions) {
    item { KeepDataRow(uiState.preferences.cacheRetentionMonths, actions.onKeepData) }
    // Securo 0.21's managed backups; restoring needs the identity check, like the export.
    item {
        ActionRow(
            R.string.feature_settings_ui_backups_title,
            stringResource(R.string.feature_settings_ui_backups_row_summary),
            onClick = actions.onOpenBackups,
        )
    }
    item {
        ActionRow(
            title = R.string.feature_settings_ui_export,
            subtitle = stringResource(R.string.feature_settings_ui_export_body),
            enabled = !uiState.isWorking,
            onClick = actions.onExport,
        )
    }
    // Business workspaces only: the server refuses the accountant export elsewhere (403).
    if (workspace?.kind == WorkspaceKind.BUSINESS.value) {
        item {
            ActionRow(
                title = R.string.feature_settings_ui_accountant,
                subtitle = stringResource(R.string.feature_settings_ui_accountant_body),
                enabled = !uiState.isWorking,
                onClick = actions.onAccountantExport,
            )
        }
    }
    item {
        ActionRow(
            title = R.string.feature_settings_ui_clear_cache,
            subtitle = stringResource(R.string.feature_settings_ui_clear_cache_body),
            enabled = !uiState.isWorking,
            onClick = actions.onClearCache,
        )
    }
}

@PreviewLightDark
@Composable
private fun SettingsPagesPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column { SettingsPage.entries.forEach { SettingsPageRow(it) {} } }
        }
    }
}
