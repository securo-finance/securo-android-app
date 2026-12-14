package com.usesecuro.core.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.theme.INDICATOR_TINT_ALPHA
import com.usesecuro.core.designsystem.theme.SecuroTheme
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/**
 * What the active workspace lets the user do (spec rules 12 and 13). [canWrite] is false for
 * Securo's viewer role, whose changes the server refuses. [modules] are Securo's module ids
 * (`enabled_modules`: "transactions", "budgets", "split_groups", ...); `null` until known, or when
 * the server doesn't send them, which shows every module. [closingOn] is the day a managed
 * instance's operator closes the user's account: until then no workspace can be written, and the
 * notices say so instead of sending the user to a workspace owner who can't help. [suspended] is a
 * workspace the server holds read-only (a subscription that lapsed, or an administrator); with
 * [renewUrl], the store page where its owner renews (only builds sold in a store have one).
 */
@Immutable
data class WorkspaceAccess(
    val canWrite: Boolean = true,
    val modules: Set<String>? = null,
    val closingOn: LocalDate? = null,
    val suspended: Boolean = false,
    val renewUrl: String? = null,
) {
    fun shows(module: String): Boolean = modules?.contains(module) ?: true
}

/** Provided by the app shell from the active workspace; full access until it's known. */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalWorkspaceAccess = staticCompositionLocalOf { WorkspaceAccess() }

/** Shown in an editor instead of Save and Delete when the workspace is view-only. */
@Composable
fun ReadOnlyNotice(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.padding(dims.spacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            Icon(
                Icons.Rounded.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val access = LocalWorkspaceAccess.current
            val closingOn = access.closingOn
            Text(
                when {
                    closingOn != null -> accountClosingText(closingOn)
                    access.suspended -> stringResource(R.string.core_ui_workspace_suspended)
                    else -> stringResource(R.string.core_ui_read_only_workspace)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Across the top of the main sections while the account is being closed, like the web app's
 * notice: amber and with the day in words, so the missing add buttons read as the account's state
 * and not as something broken. Announced politely once when it appears.
 */
@Composable
fun AccountClosingBanner(
    closingOn: LocalDate,
    modifier: Modifier = Modifier,
    /** At the very top: its tint runs up behind the status bar, like the offline banner's. */
    clearStatusBar: Boolean = true,
) {
    val dims = MaterialTheme.dims
    val warning = SecuroTheme.extendedColors.warning
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(warning.copy(alpha = INDICATOR_TINT_ALPHA))
            .then(if (clearStatusBar) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Icon(
            Icons.Rounded.EventBusy,
            contentDescription = null,
            tint = warning,
            modifier = Modifier.size(dims.icon.medium),
        )
        Text(
            accountClosingText(closingOn),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Across the top of the main sections while the workspace is suspended, like the web app's notice,
 * so the missing add buttons read as the workspace's state and not as something broken. With
 * [onRenew] (the owner, on a build sold in a store) it carries the one way back: renewing on the
 * store's own page, which keeps the payment. Announced politely once when it appears.
 */
@Composable
fun WorkspaceSuspendedBanner(
    onRenew: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** At the very top: its tint runs up behind the status bar, like the offline banner's. */
    clearStatusBar: Boolean = true,
) {
    val dims = MaterialTheme.dims
    val warning = SecuroTheme.extendedColors.warning
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(warning.copy(alpha = INDICATOR_TINT_ALPHA))
            .then(if (clearStatusBar) Modifier.statusBarsPadding() else Modifier)
            .padding(start = dims.spacing.l, end = if (onRenew != null) dims.spacing.s else dims.spacing.l)
            .padding(vertical = dims.spacing.s)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Icon(
            Icons.Rounded.PauseCircle,
            contentDescription = null,
            tint = warning,
            modifier = Modifier.size(dims.icon.medium),
        )
        Text(
            stringResource(
                if (onRenew != null) R.string.core_ui_workspace_suspended_renew else R.string.core_ui_workspace_suspended,
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (onRenew != null) {
            TextButton(onClick = onRenew) {
                Text(stringResource(R.string.core_ui_renew_subscription))
            }
        }
    }
}

/** "Your account closes on 20 Dec 2026. Until then…", the date in the user's locale. */
@Composable
private fun accountClosingText(closingOn: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    return stringResource(R.string.core_ui_account_closing, closingOn.toJavaLocalDate().format(formatter))
}
