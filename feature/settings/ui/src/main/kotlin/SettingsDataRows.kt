package com.usesecuro.feature.settings.ui

import android.annotation.SuppressLint
import androidx.compose.runtime.ReadOnlyComposable
import android.Manifest
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import com.usesecuro.core.model.DEFAULT_RETENTION_MONTHS
import com.usesecuro.core.model.KEEP_FOREVER
import com.usesecuro.core.model.RETENTION_CHOICES_MONTHS
import com.usesecuro.core.ui.permission.PermissionDialogs
import com.usesecuro.core.ui.permission.rememberPermissionState

/**
 * Preferences › Notifications › Budget alerts. Turning it on asks for the notification permission
 * first on Android 13+ (and explains, or points to Settings, after a refusal); it turns on once
 * granted. While on but blocked, the row says so.
 */
@Composable
internal fun BudgetNotificationsRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    // Only the permission's name below Android 13, where it's never asked for (needsPermission).
    @SuppressLint("InlinedApi")
    val permission = rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS) { granted ->
        if (granted) onCheckedChange(true)
    }
    val context = LocalContext.current
    // Read again whenever the permission's state is (on return from the system settings).
    val blocked =
        checked && ((needsPermission && !permission.isGranted) || !NotificationManagerCompat.from(
            context
        ).areNotificationsEnabled())
    SwitchRow(
        title = R.string.feature_settings_ui_budget_notifications,
        subtitle = if (blocked) R.string.feature_settings_ui_budget_notifications_blocked else R.string.feature_settings_ui_budget_notifications_body,
        checked = checked,
        onCheckedChange = { enable ->
            if (enable && needsPermission && !permission.isGranted) permission.request() else onCheckedChange(
                enable
            )
        },
    )
    PermissionDialogs(
        state = permission,
        title = stringResource(R.string.feature_settings_ui_notifications_permission_title),
        rationale = stringResource(R.string.feature_settings_ui_notifications_permission_body),
    )
}

/** Preferences › Data › Keep data on this device: 6, 12 or 24 months, or forever, in a sheet. */
@Composable
internal fun KeepDataRow(months: Int, onSelect: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ActionRow(
        title = R.string.feature_settings_ui_keep_data,
        subtitle = retentionLabel(months),
    ) { open = true }
    if (open) {
        ChoiceSheet(
            title = stringResource(R.string.feature_settings_ui_keep_data),
            description = stringResource(R.string.feature_settings_ui_keep_data_body),
            options = RETENTION_CHOICES_MONTHS.map { it to retentionLabel(it) },
            selected = months,
            onSelect = onSelect,
            onDismiss = { open = false },
        )
    }
}

@Composable
@ReadOnlyComposable
internal fun retentionLabel(months: Int): String = when (months) {
    KEEP_FOREVER -> stringResource(R.string.feature_settings_ui_keep_data_forever)
    DEFAULT_RETENTION_MONTHS -> pluralStringResource(
        R.plurals.feature_settings_ui_keep_data_default,
        months,
        months
    )

    else -> pluralStringResource(R.plurals.feature_settings_ui_keep_data_months, months, months)
}
