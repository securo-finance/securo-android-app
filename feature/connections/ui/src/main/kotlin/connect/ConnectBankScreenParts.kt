package com.usesecuro.feature.connections.ui.connect

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.Institution
import com.usesecuro.feature.connections.ui.R
import com.usesecuro.feature.connections.ui.connectionsErrorText
import com.usesecuro.feature.connections.ui.tokenPageFor
import java.util.Locale

/** Country codes with their names in [locale], sorted by name. */
internal fun countryNames(codes: List<String>, locale: Locale): List<Pair<String, String>> =
    codes.map { code ->
        code to (Locale.Builder().setRegion(code).build().getDisplayCountry(locale)
            .ifBlank { code })
    }
        .sortedBy { it.second }

@Composable
internal fun StepTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier)
}

@Composable
internal fun FailureText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier
    )
}

@Composable
internal fun ProviderRow(
    provider: BankProvider,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val how = when (provider.flow) {
        ConnectFlow.TOKEN -> R.string.feature_connections_ui_flow_token
        ConnectFlow.OAUTH -> R.string.feature_connections_ui_flow_oauth
        ConnectFlow.WIDGET, ConnectFlow.UNKNOWN -> R.string.feature_connections_ui_flow_web
    }
    ListItem(
        supportingContent = { Text(stringResource(how)) },
        modifier = modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(provider.displayName)
            // The connection finishes in Securo's web app, not here (CLAUDE.md, Deferred).
            if (provider.flow == ConnectFlow.OAUTH) BetaBadge()
        }
    }
}

@Composable
internal fun CountryRow(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListItem(modifier = modifier.clickable(onClick = onClick)) { Text(name) }
}

@Composable
internal fun BankRow(bank: Institution, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ListItem(modifier = modifier.clickable(onClick = onClick)) { Text(bank.displayName) }
}

@Composable
internal fun BankSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    SecuroTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        placeholder = { Text(stringResource(R.string.feature_connections_ui_search_banks)) },
    )
}

/** How the bank's consent page works out, said before the user picks a bank. */
@Composable
internal fun BrowserNote(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.feature_connections_ui_choose_country),
                    style = MaterialTheme.typography.titleSmall
                )
                BetaBadge()
            }
            Text(
                stringResource(R.string.feature_connections_ui_browser_note),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.feature_connections_ui_beta_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Paste a setup token (SimpleFIN): not a bank password, sent to the server once and not kept. */
@Composable
internal fun TokenStep(
    step: ConnectStep.Token,
    uiState: ConnectBankUiState,
    actions: ConnectBankActions,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var visible by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        val intro =
            if (step.reconnectId != null) R.string.feature_connections_ui_token_renew_intro else R.string.feature_connections_ui_token_intro
        Text(
            stringResource(intro, step.provider.displayName),
            style = MaterialTheme.typography.bodyMedium
        )
        tokenPageFor(step.provider.name)?.let { page ->
            OutlinedButton(
                onClick = { actions.onOpenProviderPage(page) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.small)
                )
                Text(
                    stringResource(R.string.feature_connections_ui_token_get),
                    modifier = Modifier.padding(start = dims.spacing.s)
                )
            }
        }
        SecuroTextField(
            value = uiState.token,
            onValueChange = actions.onTokenChange,
            modifier = Modifier.fillMaxWidth()
                .focusRequester(rememberAutoFocus(enabled = !uiState.isWorking)),
            label = { Text(stringResource(R.string.feature_connections_ui_token_label)) },
            singleLine = true,
            enabled = !uiState.isWorking,
            passwordVisible = visible,
            trailingIcon = {
                PasswordVisibilityButton(
                    visible = visible,
                    onToggle = { visible = !visible })
            },
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            isError = uiState.failure != null,
            supportingText = uiState.failure?.let { failure ->
                {
                    Text(
                        connectionsErrorText(
                            failure,
                            uiState.failureDetail
                        )
                    )
                }
            },
        )
        if (step.provider.supportsAssetSync && step.reconnectId == null) {
            ListItem(
                supportingContent = { Text(stringResource(R.string.feature_connections_ui_sync_assets_body)) },
                trailingContent = { SecuroSwitch(checked = uiState.syncAssets, onCheckedChange = null) },
                modifier = Modifier.toggleable(
                    value = uiState.syncAssets,
                    role = Role.Switch,
                    onValueChange = actions.onSyncAssetsChange
                ),
            ) { Text(stringResource(R.string.feature_connections_ui_sync_assets)) }
        }
        Button(
            onClick = actions.onConnectWithToken,
            enabled = uiState.token.isNotBlank() && !uiState.isWorking,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (uiState.isWorking) {
                CircularProgressIndicator(
                    Modifier.size(dims.progress.small),
                    strokeWidth = dims.progress.stroke
                )
            } else {
                Text(stringResource(R.string.feature_connections_ui_connect_button))
            }
        }
    }
}

/** A provider whose own window runs only in Securo's web app (Pluggy). */
@Composable
internal fun WebOnlyStep(
    provider: BankProvider,
    hasWeb: Boolean,
    onOpenWeb: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        Text(
            stringResource(R.string.feature_connections_ui_web_only, provider.displayName),
            style = MaterialTheme.typography.bodyMedium
        )
        if (hasWeb) {
            Button(
                onClick = onOpenWeb,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_connections_ui_open_web)) }
        }
    }
}

/** The bank's page is open in the browser; Securo's web app finishes the connection there. */
@Composable
internal fun InBrowserStep(bank: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        StepTitle(stringResource(R.string.feature_connections_ui_in_browser_title))
        Text(
            stringResource(R.string.feature_connections_ui_in_browser_body, bank),
            style = MaterialTheme.typography.bodyMedium
        )
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.feature_connections_ui_done)) }
    }
}

/** Marks a flow that works but isn't finished in the app yet (Enable Banking). */
@Composable
private fun BetaBadge(modifier: Modifier = Modifier) {
    StatusBadge(
        text = stringResource(R.string.feature_connections_ui_beta),
        color = MaterialTheme.colorScheme.tertiary,
        modifier = modifier,
    )
}
