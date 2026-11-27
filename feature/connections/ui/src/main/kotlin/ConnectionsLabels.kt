package com.usesecuro.feature.connections.ui

import androidx.compose.runtime.ReadOnlyComposable
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError

@get:StringRes
internal val ConnectionsError.messageRes: Int
    get() = when (this) {
        ConnectionsError.OFFLINE -> R.string.feature_connections_ui_error_offline
        ConnectionsError.UNTRUSTED_CERTIFICATE -> R.string.feature_connections_ui_error_certificate
        ConnectionsError.SERVER_ERROR -> R.string.feature_connections_ui_error_server
        ConnectionsError.TOO_LARGE -> R.string.feature_connections_ui_error_too_large
        ConnectionsError.READ_ONLY -> R.string.feature_connections_ui_error_read_only
        ConnectionsError.NOT_FOUND -> R.string.feature_connections_ui_error_not_found
        ConnectionsError.REJECTED -> R.string.feature_connections_ui_error_rejected
        ConnectionsError.NEEDS_RECONNECT -> R.string.feature_connections_ui_error_needs_reconnect
        ConnectionsError.NO_ACCOUNTS_SHARED -> R.string.feature_connections_ui_error_no_accounts
        ConnectionsError.TOKEN_USED -> R.string.feature_connections_ui_error_token_used
        ConnectionsError.SESSION_EXPIRED -> R.string.feature_connections_ui_error_session_expired
        ConnectionsError.NOT_CONFIGURED -> R.string.feature_connections_ui_error_not_configured
    }

/** Securo's text when it gave one (already made safe), else the error's own words. */
@Composable
@ReadOnlyComposable
internal fun connectionsErrorText(error: ConnectionsError, detail: String?): String =
    detail ?: stringResource(error.messageRes)

@Composable
@ReadOnlyComposable
internal fun statusText(status: ConnectionStatus): String = stringResource(
    when (status) {
        ConnectionStatus.ACTIVE -> R.string.feature_connections_ui_status_active
        ConnectionStatus.ERROR -> R.string.feature_connections_ui_status_error
        ConnectionStatus.EXPIRED -> R.string.feature_connections_ui_status_expired
        ConnectionStatus.OTHER -> R.string.feature_connections_ui_status_other
    },
)

@Composable
@ReadOnlyComposable
internal fun statusColor(status: ConnectionStatus): Color = when (status) {
    ConnectionStatus.ACTIVE -> SecuroTheme.extendedColors.income
    ConnectionStatus.EXPIRED, ConnectionStatus.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
    ConnectionStatus.ERROR -> MaterialTheme.colorScheme.error
}

/** The connection's name; a link spanning several banks is named after its provider. */
@Composable
@ReadOnlyComposable
internal fun connectionName(connection: BankConnection, provider: BankProvider?): String =
    if (connection.institutionCount > 1) {
        pluralStringResource(
            R.plurals.feature_connections_ui_multi_bank,
            connection.institutionCount,
            provider?.displayName ?: connection.provider,
            connection.institutionCount
        )
    } else {
        connection.name
    }

/** Where a provider's setup token is made, for the providers that use one. */
internal fun tokenPageFor(provider: String): String? = when (provider) {
    "simplefin" -> "https://bridge.simplefin.org/simplefin/create"
    else -> null
}

/** Opens [url] in the browser (never inside the app); `false` when the phone has none. */
internal fun Context.openInBrowser(url: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    true
} catch (_: ActivityNotFoundException) {
    false
}
