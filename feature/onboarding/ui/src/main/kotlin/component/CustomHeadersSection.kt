package com.usesecuro.feature.onboarding.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CustomHeaderError
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.feature.onboarding.ui.HeaderField
import com.usesecuro.feature.onboarding.ui.OnboardingAction
import com.usesecuro.feature.onboarding.ui.R

/**
 * Optional headers for servers behind an authenticating proxy, such as Cloudflare Access's service
 * token. The values are secrets, so they are masked like passwords.
 */
@Composable
internal fun CustomHeadersSection(
    headers: List<HeaderField>,
    errors: Map<Int, CustomHeaderError>,
    enabled: Boolean,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            Text(
                text = stringResource(R.string.feature_onboarding_ui_headers_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.feature_onboarding_ui_headers_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            headers.forEach { header ->
                // Keyed, so removing a header never leaves the next one's value showing.
                key(header.id) {
                    HeaderFields(header, errors[header.id], enabled, onAction)
                }
            }
            OutlinedButton(enabled = enabled, onClick = { onAction(OnboardingAction.HeaderAdded) }) {
                Text(stringResource(R.string.feature_onboarding_ui_header_add))
            }
        }
    }
}

@Composable
private fun HeaderFields(
    header: HeaderField,
    error: CustomHeaderError?,
    enabled: Boolean,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var valueVisible by remember { mutableStateOf(false) }
    val valueError = error?.takeIf { it == CustomHeaderError.INVALID_VALUE }
    val valueHint = valueError?.messageRes()
        ?: R.string.feature_onboarding_ui_header_value_saved.takeIf { header.hasSavedValue && header.value.isEmpty() }
    val nameError = error?.takeIf { it != CustomHeaderError.INVALID_VALUE }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
        SecuroTextField(
            value = header.name,
            onValueChange = { onAction(OnboardingAction.HeaderChanged(header.copy(name = it))) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_header_name)) },
            isError = nameError != null,
            supportingText = nameError?.let { { Text(stringResource(it.messageRes())) } },
            enabled = enabled,
            singleLine = true,
            trailingIcon = {
                IconButton(enabled = enabled, onClick = { onAction(OnboardingAction.HeaderRemoved(header.id)) }) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.feature_onboarding_ui_header_remove),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = header.value,
            onValueChange = { onAction(OnboardingAction.HeaderChanged(header.copy(value = it))) },
            label = { Text(stringResource(R.string.feature_onboarding_ui_header_value)) },
            isError = valueError != null,
            supportingText = valueHint?.let { { Text(stringResource(it)) } },
            enabled = enabled,
            singleLine = true,
            passwordVisible = valueVisible,
            trailingIcon = { PasswordVisibilityButton(valueVisible, onToggle = { valueVisible = !valueVisible }) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun CustomHeaderError.messageRes(): Int = when (this) {
    CustomHeaderError.INVALID_NAME -> R.string.feature_onboarding_ui_error_header_name
    CustomHeaderError.RESERVED_NAME -> R.string.feature_onboarding_ui_error_header_reserved
    CustomHeaderError.DUPLICATE_NAME -> R.string.feature_onboarding_ui_error_header_duplicate
    CustomHeaderError.INVALID_VALUE -> R.string.feature_onboarding_ui_error_header_value
}

@PreviewLightDark
@Composable
private fun CustomHeadersSectionPreview() {
    SecuroTheme {
        CustomHeadersSection(
            headers = listOf(HeaderField(1, "CF-Access-Client-Id", "0f1e2d.access"), HeaderField(2, "CF-Access-Client-Secret")),
            errors = mapOf(2 to CustomHeaderError.INVALID_VALUE),
            enabled = true,
            onAction = {},
        )
    }
}
