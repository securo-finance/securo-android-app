package com.usesecuro.feature.workspaces.ui.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceInvitation
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.ui.R
import com.usesecuro.feature.workspaces.ui.label
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "Pending invitations", above their rows. */
@Composable
internal fun InvitationsHeader(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.feature_workspaces_ui_invitations_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.contentWidth(),
    )
}

/**
 * An invitation not accepted yet: who, as what, until when; revoking it asks first. A suspended
 * workspace lists its invitations but can't revoke them.
 */
@Composable
internal fun InvitationRow(
    invitation: WorkspaceInvitation,
    onRevoke: (String) -> Unit,
    modifier: Modifier = Modifier,
    canRevoke: Boolean = true,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    var confirmRevoke by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier.contentWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(invitation.email, style = MaterialTheme.typography.bodyLarge)
            val role = invitation.role.label()
            val expires = invitation.expiresAtEpochMillis?.let {
                stringResource(R.string.feature_workspaces_ui_invitation_expires, mediumDate(it, locale))
            }
            Text(
                listOfNotNull(role, expires).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (canRevoke) {
            IconButton(onClick = { confirmRevoke = true }) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_workspaces_ui_invitation_revoke))
            }
        }
    }
    if (confirmRevoke && canRevoke) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_workspaces_ui_invitation_revoke),
            text = stringResource(R.string.feature_workspaces_ui_invitation_revoke_body, invitation.email),
            confirmText = stringResource(R.string.feature_workspaces_ui_invitation_revoke),
            destructive = true,
            onConfirm = {
                confirmRevoke = false
                onRevoke(invitation.id)
            },
            onDismiss = { confirmRevoke = false },
        )
    }
}

/**
 * The link of an invitation the server couldn't email, to pass on: shared through Android's share
 * sheet or copied. Anyone holding it can join once, so the copy is marked sensitive (kept out of the
 * clipboard preview).
 */
@Composable
internal fun InvitationLinkDialog(invitation: WorkspaceInvitation, onDismiss: () -> Unit) {
    val link = invitation.link ?: return
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.feature_workspaces_ui_invitation_link_title)
    SecuroAlertDialog(
        title = label,
        confirmText = stringResource(R.string.feature_workspaces_ui_invitation_share),
        onConfirm = { shareText(context, link) },
        dismissText = stringResource(R.string.feature_workspaces_ui_invitation_copy),
        onDismissClick = {
            scope.launch { clipboard.setClipEntry(ClipEntry(sensitiveClip(label, link))) }
            onDismiss()
        },
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
            Text(
                stringResource(R.string.feature_workspaces_ui_invitation_link_body, invitation.email),
                style = MaterialTheme.typography.bodyMedium,
            )
            SelectionContainer {
                Text(link, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

private fun mediumDate(epochMillis: Long, locale: java.util.Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

private fun sensitiveClip(label: String, text: String): ClipData =
    ClipData.newPlainText(label, text).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
    }

/** Android's share sheet with the link as text. */
private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        // Nothing can share text: the copy button still works.
    }
}

private val PreviewInvitation = WorkspaceInvitation(
    id = "i1",
    email = "ana@example.com",
    role = WorkspaceRole.EDITOR,
    expiresAtEpochMillis = 1_796_000_000_000,
    link = "https://securo.example/invite/abc123",
)

@PreviewLightDark
@Composable
private fun InvitationRowPreview() {
    SecuroTheme { InvitationRow(PreviewInvitation, onRevoke = {}) }
}

@PreviewLightDark
@Composable
private fun InvitationLinkDialogPreview() {
    SecuroTheme { InvitationLinkDialog(PreviewInvitation, onDismiss = {}) }
}
