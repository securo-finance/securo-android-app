package com.usesecuro.feature.workspaces.ui.settings

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.form.SaveButton
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.layout.BalancedRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.category.CategoryIconField
import com.usesecuro.core.ui.color.ColorSwatchPicker
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.profile.initialsOf
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.DEFAULT_WORKSPACE_COLOR
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceDetails
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceMember
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceStats
import com.usesecuro.feature.workspaces.ui.R
import com.usesecuro.feature.workspaces.ui.WorkspaceAvatar
import com.usesecuro.feature.workspaces.ui.WorkspaceColors
import com.usesecuro.feature.workspaces.ui.WorkspaceLanguages
import com.usesecuro.feature.workspaces.ui.label

/** Shown while a figure hasn't loaded. */
private const val MISSING_VALUE = "–"

/** Roles a member can be given here; managers are set up from the web. */
private val AssignableRoles =
    listOf(WorkspaceRole.OWNER, WorkspaceRole.EDITOR, WorkspaceRole.VIEWER)

@Composable
internal fun HeaderCard(
    workspace: Workspace,
    stats: WorkspaceStats?,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    SecuroCard(modifier.contentWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                WorkspaceAvatar(workspace)
                Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                    Text(workspace.name, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                        workspace.role?.let {
                            StatusBadge(
                                it.label(),
                                MaterialTheme.colorScheme.primary
                            )
                        }
                        if (workspace.managedByMe) StatusBadge(
                            stringResource(R.string.feature_workspaces_ui_managed),
                            MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.feature_workspaces_ui_settings_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BalancedRow(
                horizontalSpacing = dims.spacing.m,
                verticalSpacing = dims.spacing.m,
                modifier = Modifier.fillMaxWidth()
            ) {
                Stat(R.string.feature_workspaces_ui_stat_members, stats?.members?.toString())
                Stat(R.string.feature_workspaces_ui_stat_accounts, stats?.accounts?.toString())
                Stat(
                    R.string.feature_workspaces_ui_stat_transactions,
                    stats?.transactions?.toString()
                )
                Stat(
                    R.string.feature_workspaces_ui_stat_created,
                    workspace.createdOn?.let {
                        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
                            .format(it.toJavaLocalDate())
                    },
                )
            }
        }
    }
}

@Composable
private fun Stat(label: Int, value: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            // Sentence case, like every label in the app.
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value ?: MISSING_VALUE, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun DetailsCard(
    form: WorkspaceDetails,
    editable: Boolean,
    canSave: Boolean,
    onEdit: (WorkspaceDetails) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    defaultIcon: String? = null,
    /** "Only the owner can change…": not when the workspace is suspended, which its own notice says. */
    explainReadOnly: Boolean = true,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val color = form.color ?: DEFAULT_WORKSPACE_COLOR
    SecuroCard(modifier.contentWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Text(
                stringResource(R.string.feature_workspaces_ui_details),
                style = MaterialTheme.typography.titleMedium
            )
            if (!editable && explainReadOnly) Text(
                stringResource(R.string.feature_workspaces_ui_read_only),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SecuroTextField(
                value = form.name,
                onValueChange = { onEdit(form.copy(name = it)) },
                label = { Text(stringResource(R.string.feature_workspaces_ui_name)) },
                singleLine = true,
                enabled = editable,
                modifier = Modifier.fillMaxWidth(),
            )
            if (editable) {
                // The field labels itself "Icon": no section title repeating it.
                CategoryIconField(
                    // No icon of its own: the one the list shows (its kind's), not a question mark.
                    icon = form.icon?.takeIf { it.isNotBlank() } ?: defaultIcon,
                    color = color,
                    onSelect = { onEdit(form.copy(icon = it)) })
                FormSectionTitle(stringResource(R.string.feature_workspaces_ui_color))
                ColorSwatchPicker(
                    presets = WorkspaceColors,
                    selected = color,
                    onSelect = { onEdit(form.copy(color = it)) })
                // More room before the currency, so the swatches don't run into the field.
                Spacer(Modifier.height(dims.spacing.s))
            }
            CurrencyPicker(
                selectedCode = form.defaultCurrency,
                currencies = SupportedCurrency.Defaults,
                onSelect = { onEdit(form.copy(defaultCurrency = it.code)) },
                label = stringResource(R.string.feature_workspaces_ui_currency),
                enabled = editable,
            )
            DropdownField(
                label = stringResource(R.string.feature_workspaces_ui_language),
                selectedId = form.locale,
                options = WorkspaceLanguages.map { tag ->
                    DropdownOption(
                        tag,
                        Locale.forLanguageTag(tag).getDisplayName(locale)
                            .replaceFirstChar { it.titlecase(locale) })
                },
                onSelect = { onEdit(form.copy(locale = it)) },
                enabled = editable,
            )
            if (editable) {
                SaveButton(
                    text = stringResource(R.string.feature_workspaces_ui_save),
                    missing = listOfNotNull(
                        stringResource(R.string.feature_workspaces_ui_name).takeIf { form.name.isBlank() },
                    ),
                    onSave = onSave,
                    enabled = canSave,
                )
            }
        }
    }
}

@Composable
internal fun MembersHeader(
    count: Int,
    canManage: Boolean,
    onInvite: (String, WorkspaceRole) -> Unit,
    modifier: Modifier = Modifier,
    /** The server sends invitations (Securo 0.24) instead of adding accounts at once. */
    invites: Boolean = false,
) {
    var inviting by rememberSaveable { mutableStateOf(false) }
    Row(modifier.contentWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.feature_workspaces_ui_members, count),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        if (canManage) {
            TextButton(onClick = { inviting = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text(stringResource(R.string.feature_workspaces_ui_add_member))
            }
        }
    }
    if (inviting) {
        InviteDialog(
            invites = invites,
            onInvite = { email, role ->
                inviting = false
                onInvite(email, role)
            },
            onDismiss = { inviting = false },
        )
    }
}

@Composable
private fun InviteDialog(invites: Boolean, onInvite: (String, WorkspaceRole) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    var email by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf(WorkspaceRole.EDITOR) }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_workspaces_ui_add_member),
        confirmText = stringResource(if (invites) R.string.feature_workspaces_ui_send_invitation else R.string.feature_workspaces_ui_invite),
        confirmEnabled = email.contains('@'),
        onConfirm = { onInvite(email, role) },
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            if (invites) {
                Text(
                    stringResource(R.string.feature_workspaces_ui_invitation_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SecuroTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.feature_workspaces_ui_email)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
            )
            DropdownField(
                label = stringResource(R.string.feature_workspaces_ui_role),
                selectedId = role.name,
                options = AssignableRoles.map { DropdownOption(it.name, it.label()) },
                onSelect = { role = WorkspaceRole.valueOf(it) },
            )
        }
    }
}

@Composable
internal fun MemberRow(
    member: WorkspaceMember,
    canManage: Boolean,
    onChangeRole: (String, WorkspaceRole) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
    canChangeRoles: Boolean = true,
) {
    val dims = MaterialTheme.dims
    var menu by remember { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier.contentWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
    ) {
        Box(
            Modifier.size(dims.avatar.medium)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initialsOf(member.displayName, member.email).orEmpty(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.labelLarge
            )
        }
        Text(
            text = if (member.isMe) stringResource(
                R.string.feature_workspaces_ui_you,
                member.email
            ) else member.email,
            modifier = Modifier.weight(1f),
        )
        member.role?.let { StatusBadge(it.label(), MaterialTheme.colorScheme.primary) }
        if (canManage && !member.isMe) {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.feature_workspaces_ui_member_actions)
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
                    CappedFontScale {
                        // A suspended workspace keeps its roles; the member can still be removed.
                        AssignableRoles.filter { it != member.role && canChangeRoles }.forEach { role ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            R.string.feature_workspaces_ui_make_role,
                                            role.label()
                                        )
                                    )
                                },
                                onClick = {
                                    menu = false
                                    onChangeRole(member.userId, role)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feature_workspaces_ui_remove_member)) },
                            onClick = {
                                menu = false
                                confirmRemove = true
                            },
                        )
                    }
                }
            }
        }
    }
    if (confirmRemove) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_workspaces_ui_remove_member),
            text = stringResource(R.string.feature_workspaces_ui_remove_member_body, member.email),
            confirmText = stringResource(R.string.feature_workspaces_ui_remove),
            destructive = true,
            onConfirm = {
                confirmRemove = false
                onRemove(member.userId)
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

/** Securo 0.22: opens the document-reading settings (which LLM connection reads receipts/statements). */
@Composable
internal fun DocumentAiCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.contentWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_workspaces_ui_document_ai),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.feature_workspaces_ui_document_ai_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_workspaces_ui_document_ai_manage))
            }
        }
    }
}

@Composable
internal fun DangerZone(onArchive: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    var confirm by rememberSaveable { mutableStateOf(false) }
    SecuroCard(modifier.contentWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_workspaces_ui_danger_zone),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.feature_workspaces_ui_archive_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.feature_workspaces_ui_archive),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
    if (confirm) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_workspaces_ui_archive),
            text = stringResource(R.string.feature_workspaces_ui_archive_body),
            confirmText = stringResource(R.string.feature_workspaces_ui_archive_confirm),
            destructive = true,
            onConfirm = {
                confirm = false
                onArchive()
            },
            onDismiss = { confirm = false },
        )
    }
}
