package com.usesecuro.feature.settings.ui.twofactor

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.form.SecuroTextField
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.feature.settings.repositoryapi.TwoFactorSetup
import com.usesecuro.feature.settings.ui.R

@Composable
internal fun StatusLine(enabled: Boolean, modifier: Modifier = Modifier) {
    StatusBadge(
        text = stringResource(if (enabled) R.string.feature_settings_ui_two_factor_on else R.string.feature_settings_ui_two_factor_off),
        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        modifier = modifier,
    )
}

/**
 * Step 1 adds the secret to an authenticator (QR, link or key); step 2 confirms it with a code. The
 * code field doesn't take the keyboard on open: it would cover the QR the user scans first.
 */
@Composable
internal fun ColumnScope.SetupSection(
    setup: TwoFactorSetup,
    isWorking: Boolean,
    onEnable: (String) -> Unit
) {
    val dims = MaterialTheme.dims
    val context = LocalContext.current
    var noApp by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }

    Text(
        stringResource(R.string.feature_settings_ui_two_factor_step_add),
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        stringResource(R.string.feature_settings_ui_two_factor_step_add_body),
        style = MaterialTheme.typography.bodyMedium
    )
    SecuroCard(Modifier.align(Alignment.CenterHorizontally)) {
        QrCode(
            content = setup.otpauthUri,
            contentDescription = stringResource(R.string.feature_settings_ui_two_factor_qr),
            modifier = Modifier.padding(dims.spacing.m).fillMaxWidth(QR_WIDTH),
        )
    }
    OutlinedButton(
        onClick = {
            noApp = try {
                context.startActivity(Intent(Intent.ACTION_VIEW, setup.otpauthUri.toUri()))
                false
            } catch (_: ActivityNotFoundException) {
                true
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
        Text(
            stringResource(R.string.feature_settings_ui_two_factor_open_app),
            Modifier.padding(start = dims.spacing.s)
        )
    }
    if (noApp) {
        Text(
            stringResource(R.string.feature_settings_ui_two_factor_no_app),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
    SetupKey(setup.secret)

    Text(
        stringResource(R.string.feature_settings_ui_two_factor_step_code),
        style = MaterialTheme.typography.titleMedium
    )
    CodeField(code, onChange = { code = it }, enabled = !isWorking)
    Button(
        onClick = { onEnable(code) },
        enabled = code.length == CODE_LENGTH && !isWorking,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.feature_settings_ui_two_factor_turn_on))
    }
}

/** The key in groups of four (how authenticators show it), with a copy button. */
@Composable
private fun SetupKey(secret: String, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.feature_settings_ui_two_factor_key)
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                secret.chunked(KEY_GROUP).joinToString(" "),
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Monospace
            )
        }
        IconButton(
            onClick = {
                val clip = ClipData.newPlainText(label, secret)
                // Keeps the key out of the clipboard preview Android 13+ shows.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    clip.description.extras = PersistableBundle().apply {
                        putBoolean(
                            ClipDescription.EXTRA_IS_SENSITIVE,
                            true
                        )
                    }
                }
                scope.launch { clipboard.setClipEntry(ClipEntry(clip)) }
            },
        ) {
            Icon(
                Icons.Rounded.ContentCopy,
                contentDescription = stringResource(R.string.feature_settings_ui_two_factor_copy)
            )
        }
    }
}

/** On: the password and a current code turn it off (Securo asks for both). */
@Composable
internal fun ColumnScope.TurnOffSection(
    isWorking: Boolean,
    onDisable: (CharArray, String) -> Unit
) {
    // Not saveable: the password must not reach the saved instance state.
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }

    StatusLine(enabled = true)
    Text(
        stringResource(R.string.feature_settings_ui_two_factor_enabled_body),
        style = MaterialTheme.typography.bodyLarge
    )
    Text(
        stringResource(R.string.feature_settings_ui_two_factor_turn_off_body),
        style = MaterialTheme.typography.bodyMedium
    )
    SecuroTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text(stringResource(R.string.feature_settings_ui_two_factor_password)) },
        singleLine = true,
        enabled = !isWorking,
        passwordVisible = visible,
        trailingIcon = {
            PasswordVisibilityButton(
                visible = visible,
                onToggle = { visible = !visible })
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    CodeField(code, onChange = { code = it }, enabled = !isWorking)
    OutlinedButton(
        onClick = {
            onDisable(password.toCharArray(), code)
            password = ""
        },
        enabled = password.isNotEmpty() && code.length == CODE_LENGTH && !isWorking,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_settings_ui_two_factor_turn_off))
    }
}

/** Digits only, at most six. */
@Composable
private fun CodeField(
    code: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    SecuroTextField(
        value = code,
        onValueChange = { value -> onChange(value.filter(Char::isDigit).take(CODE_LENGTH)) },
        label = { Text(stringResource(R.string.feature_settings_ui_two_factor_code)) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = modifier.fillMaxWidth(),
    )
}

/** The QR takes most of the column, leaving the card's edges visible. */
private const val QR_WIDTH = 0.8f
private const val KEY_GROUP = 4
