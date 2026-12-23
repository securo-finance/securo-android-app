package com.usesecuro.feature.settings.ui

import com.usesecuro.core.ui.layout.SectionHeading
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.ReadOnlyComposable
import android.os.Build
import kotlinx.datetime.LocalDate
import com.usesecuro.core.model.UserPreferences
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.TextAutoSize
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.avatarColor
import com.usesecuro.feature.workspaces.repositoryapi.avatarIcon
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.DISABLED_ALPHA
import com.usesecuro.core.model.DEFAULT_ATTACHMENT_SIZE_MB
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.ui.profile.initialsOf
import com.usesecuro.feature.auth.repositoryapi.FingerprintSetupResult


/** "5 MB", or "10 MB (default)". */
@Composable
@ReadOnlyComposable
internal fun attachmentSizeLabel(megabytes: Int): String =
    if (megabytes == DEFAULT_ATTACHMENT_SIZE_MB) {
        stringResource(R.string.feature_settings_ui_attachment_size_default, megabytes)
    } else {
        stringResource(R.string.feature_settings_ui_attachment_size_value, megabytes)
    }

/** The server is trusted only through a certificate authority installed on this phone. */
@Composable
internal fun UserCaWarning() {
    val dims = MaterialTheme.dims
    androidx.compose.material3.Card(
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                stringResource(R.string.feature_settings_ui_user_ca_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                stringResource(R.string.feature_settings_ui_user_ca_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

/** The phone has no PIN, pattern or password, so the app's confirm-identity checks are inert. */
@Composable
internal fun DeviceLockWarning() {
    val dims = MaterialTheme.dims
    androidx.compose.material3.Card(
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                stringResource(R.string.feature_settings_ui_device_lock_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                stringResource(R.string.feature_settings_ui_device_lock_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
internal fun SectionTitle(title: Int) {
    val dims = MaterialTheme.dims
    SectionHeading(
        stringResource(title),
        modifier = Modifier
            .padding(
                start = dims.spacing.l,
                end = dims.spacing.l,
                top = dims.spacing.xl,
                bottom = dims.spacing.xs
            ),
    )
}

@Composable
internal fun InfoRow(title: String, subtitle: String?) {
    val dims = MaterialTheme.dims
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        subtitle?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ActionRow(
    title: Int,
    subtitle: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    /** It opens a screen of its own: a chevron at the end says so, like Organize's rows. */
    opensScreen: Boolean = false,
    onClick: () -> Unit
) {
    val dims = MaterialTheme.dims
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    // A destructive action reads as one (the error color), like every Delete button in the app.
    val titleColor =
        if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor.copy(alpha = alpha)
            )
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                )
            }
        }
        if (opensScreen) ScreenChevron()
    }
}

/** The end of a row that opens a screen; mirrors in right-to-left layouts, like the back arrows. */
@Composable
private fun ScreenChevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Opens the notification settings (which kinds show), on servers that have notifications. */
@Composable
internal fun NotificationsRow(onClick: () -> Unit) {
    ActionRow(
        R.string.feature_settings_ui_notifications,
        subtitle = stringResource(R.string.feature_settings_ui_notifications_subtitle),
        opensScreen = true,
        onClick = onClick,
    )
}

/** The workspace in use (its avatar, name and role), opening the switcher; a plain row until it's known. */
@Composable
internal fun WorkspaceRow(workspace: Workspace?, onClick: () -> Unit) {
    if (workspace == null) return ActionRow(
        R.string.feature_settings_ui_workspaces,
        opensScreen = true,
        onClick = onClick
    )
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        CategoryAvatar(icon = workspace.avatarIcon, color = workspace.avatarColor)
        Column(Modifier.weight(1f)) {
            Text(workspace.name, style = MaterialTheme.typography.bodyLarge)
            val role = workspace.role?.let { stringResource(it.labelRes) }
            Text(
                text = role?.let {
                    stringResource(
                        R.string.feature_settings_ui_workspace_subtitle_role,
                        it
                    )
                }
                    ?: stringResource(R.string.feature_settings_ui_workspace_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // It opens a screen (the switcher), like Organize's rows: the same chevron says so.
        ScreenChevron()
    }
}

private val WorkspaceRole.labelRes: Int
    get() = when (this) {
        WorkspaceRole.OWNER -> R.string.feature_settings_ui_workspace_owner
        WorkspaceRole.EDITOR -> R.string.feature_settings_ui_workspace_editor
        WorkspaceRole.VIEWER -> R.string.feature_settings_ui_workspace_viewer
        WorkspaceRole.MANAGER -> R.string.feature_settings_ui_workspace_manager
    }

@Composable
internal fun SwitchRow(
    title: Int,
    subtitle: Int,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .fillMaxWidth()
            // toggleable (not clickable) so screen readers also announce "on" / "off".
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = dims.spacing.l)
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // The row handles clicks, so screen readers announce one control.
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null,
            enabled = enabled
        )
    }
}

@Composable
internal fun appVersion(): String {
    val context = LocalContext.current
    return remember {
        runCatching {
            context.packageManager.getPackageInfo(
                context.packageName,
                0
            ).versionName
        }.getOrNull().orEmpty()
    }
}

internal val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.feature_settings_ui_theme_system
        ThemeMode.LIGHT -> R.string.feature_settings_ui_theme_light
        ThemeMode.DARK -> R.string.feature_settings_ui_theme_dark
    }

/**
 * The accountant export's file picker and date-range sheet (opened from the business-only row). The
 * chosen range waits in [range] while the "create document" picker is open; once a destination is
 * picked, [onExport] streams the zip there.
 */
@Composable
internal fun AccountantExport(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onExport: (start: LocalDate, end: LocalDate, uri: String) -> Unit,
) {
    var range by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            val chosen = range
            range = null
            if (uri != null && chosen != null) onExport(chosen.first, chosen.second, uri.toString())
        }
    if (open) {
        AccountantExportSheet(
            onDownload = { start, end ->
                onOpenChange(false)
                range = start to end
                launcher.launch("securo-accountant-${start}_$end.zip")
            },
            onDismiss = { onOpenChange(false) },
        )
    }
}

@Composable
@ReadOnlyComposable
internal fun messageText(message: SettingsMessage): String = when (message) {
    SettingsMessage.PasswordChanged -> stringResource(R.string.feature_settings_ui_password_changed)
    SettingsMessage.PasswordChangedFingerprintOff -> stringResource(R.string.feature_settings_ui_password_changed_fingerprint_off)
    SettingsMessage.BackupExported -> stringResource(R.string.feature_settings_ui_export_done)
    SettingsMessage.AccountantExported -> stringResource(R.string.feature_settings_ui_accountant_done)
    SettingsMessage.CacheCleared -> stringResource(R.string.feature_settings_ui_clear_cache_done)
    is SettingsMessage.CurrencyChanged -> stringResource(
        R.string.feature_settings_ui_primary_currency_done,
        message.code
    )

    SettingsMessage.IdentityFailed -> stringResource(R.string.feature_settings_ui_identity_failed)
    is SettingsMessage.Fingerprint -> stringResource(
        when (message.result) {
            FingerprintSetupResult.WRONG_PASSWORD -> R.string.feature_settings_ui_fingerprint_wrong_password
            FingerprintSetupResult.OFFLINE -> R.string.feature_settings_ui_error_offline
            FingerprintSetupResult.FAILED, FingerprintSetupResult.ENABLED -> R.string.feature_settings_ui_identity_failed
        },
    )

    is SettingsMessage.Failed -> message.detail?.takeIf { message.error == com.usesecuro.feature.settings.repositoryapi.SettingsError.REJECTED }
        ?: stringResource(message.error.messageRes)
}

internal val com.usesecuro.feature.settings.repositoryapi.SettingsError.messageRes: Int
    get() = when (this) {
        com.usesecuro.feature.settings.repositoryapi.SettingsError.OFFLINE -> R.string.feature_settings_ui_error_offline
        com.usesecuro.feature.settings.repositoryapi.SettingsError.UNTRUSTED_CERTIFICATE -> R.string.feature_settings_ui_error_certificate
        com.usesecuro.feature.settings.repositoryapi.SettingsError.REJECTED -> R.string.feature_settings_ui_error_rejected
        com.usesecuro.feature.settings.repositoryapi.SettingsError.SERVER_ERROR -> R.string.feature_settings_ui_error_server
        com.usesecuro.feature.settings.repositoryapi.SettingsError.WRITE_FAILED -> R.string.feature_settings_ui_error_write
        com.usesecuro.feature.settings.repositoryapi.SettingsError.TOO_LARGE -> R.string.feature_settings_ui_error_too_large
        com.usesecuro.feature.settings.repositoryapi.SettingsError.INVALID_CODE -> R.string.feature_settings_ui_error_invalid_code
        com.usesecuro.feature.settings.repositoryapi.SettingsError.INVALID_PASSWORD -> R.string.feature_settings_ui_error_invalid_password
    }

@Preview(showBackground = true)
@Composable
internal fun SettingsScreenPreview() {
    SecuroTheme {
        SettingsScreen(
            uiState = SettingsUiState(
                serverHost = "securo.lan",
                fingerprintAvailable = true,
                fingerprintEnabled = true
            ),
            onAction = {},
            onOpenPrivacy = {},
            onOpenLicenses = {},
        )
    }
}

/** The top bar's title: who is signed in, with their initials; the name, else the email. */
@Composable
internal fun ProfileTitle(user: SignedInUser?) {
    val dims = MaterialTheme.dims
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
    ) {
        Box(
            modifier = Modifier
                .size(dims.avatar.medium)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initialsOf(user?.name, user?.email) ?: "?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        // An email is long for the bar's headline type: it shrinks to fit rather than being cut.
        Text(
            user?.name?.takeIf { it.isNotBlank() } ?: user?.email
            ?: stringResource(R.string.feature_settings_ui_signed_in),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = MaterialTheme.typography.titleLarge.fontSize,
                maxFontSize = LocalTextStyle.current.fontSize
            ),
        )
    }
}

/**
 * The top bar's subtitle: the email when the title shows the name, and the server. [maskServer]
 * (Preferences › Privacy) replaces the domain with dots, for screenshots or screen-sharing; the
 * sign-in screen still shows it in full.
 */
@Composable
internal fun ProfileSubtitle(user: SignedInUser?, serverHost: String?, maskServer: Boolean = false) {
    Column {
        if (!user?.name.isNullOrBlank()) user?.email?.let {
            Text(
                it,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        serverHost?.let { host ->
            val shown = if (maskServer) MASKED_SERVER_HOST else host
            Text(
                stringResource(R.string.feature_settings_ui_on_server, shown),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** What [ProfileSubtitle] shows for the server domain when masking is on. */
private const val MASKED_SERVER_HOST = "•••••••"

/**
 * "Lock the Taxes & Fees category", recommended: turning it off asks first, saying what's lost
 * (fees spread over other categories, and "Taxes & Fees" itself editable); turning it on doesn't.
 */
@Composable
internal fun FeeCategoryLockRow(locked: Boolean, onChange: (Boolean) -> Unit) {
    var confirmUnlock by rememberSaveable { mutableStateOf(false) }
    SwitchRow(
        title = R.string.feature_settings_ui_lock_fee_category,
        subtitle = if (locked) R.string.feature_settings_ui_lock_fee_category_body else R.string.feature_settings_ui_lock_fee_category_off_body,
        checked = locked,
        onCheckedChange = { lock -> if (lock) onChange(true) else confirmUnlock = true },
    )
    if (confirmUnlock) {
        ConfirmDialog(
            title = stringResource(R.string.feature_settings_ui_unlock_fee_category_title),
            body = stringResource(R.string.feature_settings_ui_unlock_fee_category_body),
            confirm = stringResource(R.string.feature_settings_ui_unlock_fee_category),
            onConfirm = {
                confirmUnlock = false
                onChange(false)
            },
            onDismiss = { confirmUnlock = false },
        )
    }
}

/** Preferences' Appearance: theme, wallpaper colors (Android 12+) and the workspace accent. */
internal fun LazyListScope.appearanceSection(
    preferences: UserPreferences,
    onAction: (SettingsAction) -> Unit,
    onOpenTheme: () -> Unit
) {
    item {
        ActionRow(
            title = R.string.feature_settings_ui_theme,
            subtitle = stringResource(preferences.theme.labelRes),
        ) { onOpenTheme() }
    }
    // Material You needs Android 12.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        item {
            SwitchRow(
                title = R.string.feature_settings_ui_dynamic_color,
                subtitle = R.string.feature_settings_ui_dynamic_color_body,
                checked = preferences.dynamicColor,
                onCheckedChange = { onAction(SettingsAction.SetDynamicColor(it)) },
            )
        }
    }

    item {
        SwitchRow(
            title = R.string.feature_settings_ui_workspace_accent,
            subtitle = R.string.feature_settings_ui_workspace_accent_body,
            checked = preferences.workspaceAccent,
            onCheckedChange = { onAction(SettingsAction.SetWorkspaceAccent(it)) },
        )
    }
}

/** Preferences' Privacy: hide amounts, screenshots (turning them on asks for the phone's lock), ticker logos. */
internal fun LazyListScope.privacySection(
    preferences: UserPreferences,
    onAction: (SettingsAction) -> Unit,
    onAllowScreenshots: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    item {
        SwitchRow(
            title = R.string.feature_settings_ui_hide_amounts,
            subtitle = R.string.feature_settings_ui_hide_amounts_body,
            checked = preferences.hideAmounts,
            onCheckedChange = { onAction(SettingsAction.SetHideAmounts(it)) },
        )
    }
    item {
        SwitchRow(
            title = R.string.feature_settings_ui_allow_screenshots,
            subtitle = R.string.feature_settings_ui_allow_screenshots_body,
            checked = preferences.allowScreenshots,
            // Turning protection off needs the phone's lock (or fingerprint); back on doesn't.
            onCheckedChange = { allow ->
                if (allow) onAllowScreenshots() else onAction(
                    SettingsAction.SetAllowScreenshots(false)
                )
            },
        )
    }
    item {
        SwitchRow(
            title = R.string.feature_settings_ui_ticker_logos,
            subtitle = R.string.feature_settings_ui_ticker_logos_body,
            checked = preferences.showTickerLogos,
            onCheckedChange = { onAction(SettingsAction.SetShowTickerLogos(it)) },
        )
    }
    item {
        SwitchRow(
            title = R.string.feature_settings_ui_mask_server,
            subtitle = R.string.feature_settings_ui_mask_server_body,
            checked = preferences.maskServer,
            onCheckedChange = { onAction(SettingsAction.SetMaskServer(it)) },
        )
    }
    item {
        ActionRow(
            R.string.feature_settings_ui_privacy_info,
            onClick = onOpenPrivacy
        )
    }
}

/** Preferences' Transactions section: the Taxes & Fees lock and attachments. */
internal fun LazyListScope.transactionsAndAttachmentsSections(
    preferences: UserPreferences,
    onAction: (SettingsAction) -> Unit,
    onOpenAttachmentSize: () -> Unit,
) {
    item {
        FeeCategoryLockRow(preferences.lockFeeCategory) {
            onAction(SettingsAction.SetLockFeeCategory(it))
        }
    }

    item {
        SwitchRow(
            title = R.string.feature_settings_ui_attachments,
            subtitle = R.string.feature_settings_ui_attachments_body,
            checked = preferences.attachmentsEnabled,
            onCheckedChange = { onAction(SettingsAction.SetAttachmentsEnabled(it)) },
        )
    }
    item {
        // Only means something while attachments are on.
        ActionRow(
            title = R.string.feature_settings_ui_attachment_size,
            subtitle = attachmentSizeLabel(preferences.attachmentMaxSizeMb),
            enabled = preferences.attachmentsEnabled,
        ) { onOpenAttachmentSize() }
    }
}

/**
 * Preferences' About section. The supported server range only means something to whoever runs
 * their own server (it says which Securo to install next to this app): on the hosted Securo the
 * team keeps the server in step with the app, so the row is left out there.
 */
internal fun LazyListScope.aboutSection(serverHost: String?, onOpenLicenses: () -> Unit) {
    item { SectionTitle(R.string.feature_settings_ui_section_about) }
    item {
        InfoRow(
            title = stringResource(R.string.feature_settings_ui_version),
            subtitle = appVersion()
        )
    }
    item {
        if (isHostedSecuro(serverHost)) return@item
        InfoRow(
            title = stringResource(R.string.feature_settings_ui_supported_server),
            subtitle = stringResource(
                R.string.feature_settings_ui_supported_server_range,
                stringResource(R.string.feature_settings_ui_minimum_server_version),
                stringResource(R.string.feature_settings_ui_supported_server_version),
            ),
        )
    }
    item { ActionRow(R.string.feature_settings_ui_licenses, onClick = onOpenLicenses) }
}
