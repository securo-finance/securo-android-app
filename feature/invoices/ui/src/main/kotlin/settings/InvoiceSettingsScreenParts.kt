package com.usesecuro.feature.invoices.ui.settings

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.form.SegmentedLabel
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.ui.color.ColorSwatchPicker
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.LOGO_UPLOAD_LIMIT_BYTES
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.taxIdKindLabel

@Composable
private fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
private fun SwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Hint(hint)
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled
        )
    }
}

/** The preset, then the three fields it fills, then the payment terms. */
@Composable
internal fun BehaviourSection(
    form: InvoiceSettingsForm,
    enabled: Boolean,
    actions: SettingsActions,
    modifier: Modifier = Modifier
) {
    SettingsCard(stringResource(R.string.feature_invoices_ui_settings_behaviour), modifier) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            InvoicePreset.entries.forEachIndexed { index, preset ->
                SegmentedButton(
                    selected = form.preset == preset,
                    onClick = { actions.onPreset(preset) },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(index, InvoicePreset.entries.size),
                ) {
                    SegmentedLabel(stringResource(if (preset == InvoicePreset.TRACKING) R.string.feature_invoices_ui_preset_tracking else R.string.feature_invoices_ui_preset_document))
                }
            }
        }
        Hint(stringResource(if (form.preset == InvoicePreset.TRACKING) R.string.feature_invoices_ui_preset_tracking_hint else R.string.feature_invoices_ui_preset_document_hint))
        SwitchRow(
            title = stringResource(R.string.feature_invoices_ui_settings_document_required),
            hint = stringResource(R.string.feature_invoices_ui_settings_document_required_hint),
            checked = form.documentRequired,
            enabled = enabled,
            onChange = { actions.onFormChange(form.copy(documentRequired = it)) },
        )
        SwitchRow(
            title = stringResource(R.string.feature_invoices_ui_settings_issue_on_create),
            hint = stringResource(R.string.feature_invoices_ui_settings_issue_on_create_hint),
            checked = form.issuesOnCreate,
            enabled = enabled,
            onChange = { actions.onFormChange(form.copy(issuesOnCreate = it)) },
        )
        DropdownField(
            label = stringResource(R.string.feature_invoices_ui_settings_tax_fields),
            selectedId = form.taxFields.wireName,
            options = TaxFields.entries.map {
                DropdownOption(
                    it.wireName,
                    stringResource(it.labelRes)
                )
            },
            onSelect = { actions.onFormChange(form.copy(taxFields = TaxFields.fromWire(it))) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = form.paymentTerms,
            onValueChange = { actions.onFormChange(form.copy(paymentTerms = it.filter(Char::isDigit))) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_terms)) },
            supportingText = { Text(stringResource(R.string.feature_invoices_ui_settings_terms_hint)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus(enabled = enabled)),
            inputTransformation = NoLeadingZeros,
        )
    }
}

/** Prefix and series (typed), and the next number (Securo's sequence, read only). */
@Composable
internal fun NumberingSection(
    form: InvoiceSettingsForm,
    nextNumber: Int,
    enabled: Boolean,
    onFormChange: (InvoiceSettingsForm) -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsCard(stringResource(R.string.feature_invoices_ui_settings_numbering), modifier) {
        SecuroTextField(
            value = form.numberPrefix,
            onValueChange = { onFormChange(form.copy(numberPrefix = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_prefix)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = form.series,
            onValueChange = { onFormChange(form.copy(series = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_series)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
        Hint(
            stringResource(
                R.string.feature_invoices_ui_settings_next_number,
                form.numberPrefix.trim() + nextNumber
            )
        )
    }
}

/** Accent colors offered, the web's default first. */
private val AccentPresets =
    listOf("#111827", "#4F46E5", "#2563EB", "#0891B2", "#059669", "#CA8A04", "#DC2626", "#DB2777")

/** What documents print: the issuer's name, how to pay, a footer and the accent color. */
@Composable
internal fun DocumentSection(
    form: InvoiceSettingsForm,
    enabled: Boolean,
    onFormChange: (InvoiceSettingsForm) -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsCard(stringResource(R.string.feature_invoices_ui_settings_documents), modifier) {
        SecuroTextField(
            value = form.issuerDisplayName,
            onValueChange = { onFormChange(form.copy(issuerDisplayName = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_display_name)) },
            supportingText = { Text(stringResource(R.string.feature_invoices_ui_settings_display_name_hint)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = form.paymentDetails,
            onValueChange = { onFormChange(form.copy(paymentDetails = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_payment_details)) },
            supportingText = { Text(stringResource(R.string.feature_invoices_ui_settings_payment_details_hint)) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = form.footerNote,
            onValueChange = { onFormChange(form.copy(footerNote = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_footer)) },
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.feature_invoices_ui_settings_accent),
            style = MaterialTheme.typography.labelLarge
        )
        if (enabled) {
            ColorSwatchPicker(
                presets = AccentPresets,
                selected = form.accentColor ?: AccentPresets.first(),
                onSelect = { onFormChange(form.copy(accentColor = it)) })
            if (form.accentColor != null) {
                TextButton(onClick = { onFormChange(form.copy(accentColor = null)) }) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_settings_accent_default)
                    )
                }
            }
        } else {
            Hint(
                form.accentColor
                    ?: stringResource(R.string.feature_invoices_ui_settings_accent_none)
            )
        }
    }
}

/** The current logo, with replace and remove for writers. */
@Composable
internal fun LogoSection(
    logo: LogoState,
    hasLogo: Boolean,
    canWrite: Boolean,
    onPick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var confirm by rememberSaveable { mutableStateOf(false) }
    SettingsCard(stringResource(R.string.feature_invoices_ui_settings_logo), modifier) {
        val image = logo.image
        when {
            image != null -> Image(
                image,
                contentDescription = stringResource(R.string.feature_invoices_ui_settings_logo),
                modifier = Modifier.size(dims.avatar.huge * 2)
            )

            hasLogo -> CircularProgressIndicator(
                Modifier.size(dims.progress.medium),
                strokeWidth = dims.progress.stroke
            )

            else -> Hint(stringResource(R.string.feature_invoices_ui_settings_logo_none))
        }
        if (canWrite) {
            Hint(stringResource(R.string.feature_invoices_ui_settings_logo_hint))
            Row(
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onPick, enabled = !logo.isBusy) {
                    Text(stringResource(if (hasLogo) R.string.feature_invoices_ui_settings_logo_replace else R.string.feature_invoices_ui_settings_logo_add))
                }
                if (hasLogo) {
                    TextButton(onClick = { confirm = true }, enabled = !logo.isBusy) {
                        Text(
                            stringResource(R.string.feature_invoices_ui_settings_logo_remove),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (logo.isBusy) CircularProgressIndicator(
                    Modifier.size(dims.progress.small),
                    strokeWidth = dims.progress.stroke
                )
            }
        }
    }
    if (confirm) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_settings_logo_remove_title),
            text = stringResource(R.string.feature_invoices_ui_settings_logo_remove_body),
            confirmText = stringResource(R.string.feature_invoices_ui_settings_logo_remove),
            onConfirm = {
                confirm = false
                onRemove()
            },
            onDismiss = { confirm = false },
            destructive = true,
        )
    }
}

/** The legal name, address and tax registrations printed as the issuer. */
@Composable
internal fun IssuerSection(
    form: InvoiceSettingsForm,
    jurisdiction: String?,
    kinds: List<String>,
    enabled: Boolean,
    onFormChange: (InvoiceSettingsForm) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    SettingsCard(stringResource(R.string.feature_invoices_ui_settings_issuer), modifier) {
        Hint(stringResource(R.string.feature_invoices_ui_settings_issuer_hint))
        SecuroTextField(
            value = form.legalName,
            onValueChange = { onFormChange(form.copy(legalName = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_legal_name)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = form.address,
            onValueChange = { onFormChange(form.copy(address = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_settings_address)) },
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        jurisdiction?.let {
            Hint(
                stringResource(
                    R.string.feature_invoices_ui_settings_jurisdiction,
                    it.uppercase(java.util.Locale.ROOT)
                )
            )
        }
        Text(
            stringResource(R.string.feature_invoices_ui_settings_tax_ids),
            style = MaterialTheme.typography.labelLarge
        )
        if (form.taxIds.isEmpty()) Hint(stringResource(R.string.feature_invoices_ui_settings_tax_ids_none))
        form.taxIds.forEach { row ->
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                val options = (kinds + row.kind).distinct()
                SheetSelectField(
                    label = stringResource(R.string.feature_invoices_ui_settings_tax_id_kind),
                    options = options.map { SheetOption(it, taxIdKindLabel(it)) },
                    selectedId = row.kind,
                    onSelect = { onFormChange(form.withTaxId(row.copy(kind = it))) },
                    enabled = enabled,
                    searchHint = stringResource(R.string.feature_invoices_ui_settings_tax_id_search),
                    modifier = Modifier.fillMaxWidth(),
                )
                SecuroTextField(
                    value = row.value,
                    onValueChange = { onFormChange(form.withTaxId(row.copy(value = it))) },
                    label = { Text(stringResource(R.string.feature_invoices_ui_settings_tax_id_number)) },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    trailingIcon = if (enabled) {
                        {
                            IconButton(onClick = { onFormChange(form.withoutTaxId(row.key)) }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.feature_invoices_ui_settings_tax_id_remove)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (enabled) {
            TextButton(onClick = {
                onFormChange(form.withTaxIdAdded(kinds.firstOrNull { kind -> form.taxIds.none { it.kind == kind } }
                    ?: kinds.last()))
            }) {
                Text(stringResource(R.string.feature_invoices_ui_settings_tax_id_add))
            }
        }
    }
}

private val TaxFields.labelRes: Int
    get() = when (this) {
        TaxFields.HIDDEN -> R.string.feature_invoices_ui_tax_fields_hidden
        TaxFields.OPTIONAL -> R.string.feature_invoices_ui_tax_fields_optional
        TaxFields.REQUIRED -> R.string.feature_invoices_ui_tax_fields_required
    }

internal val SettingsFormError.messageRes: Int
    get() = when (this) {
        SettingsFormError.TERMS_INVALID -> R.string.feature_invoices_ui_settings_error_terms
        SettingsFormError.PREFIX_TOO_LONG -> R.string.feature_invoices_ui_settings_error_prefix
        SettingsFormError.SERIES_TOO_LONG -> R.string.feature_invoices_ui_settings_error_series
        SettingsFormError.DISPLAY_NAME_TOO_LONG, SettingsFormError.LEGAL_NAME_TOO_LONG -> R.string.feature_invoices_ui_settings_error_name
        SettingsFormError.ADDRESS_TOO_LONG -> R.string.feature_invoices_ui_settings_error_address
        SettingsFormError.TAX_ID_TOO_LONG -> R.string.feature_invoices_ui_settings_error_tax_id
        SettingsFormError.TAX_ID_REPEATED -> R.string.feature_invoices_ui_settings_error_tax_id_repeated
        SettingsFormError.COLOR_INVALID -> R.string.feature_invoices_ui_settings_error_color
    }

@Composable
@ReadOnlyComposable
internal fun logoMessageText(message: LogoMessage): String = when (message) {
    LogoMessage.Uploaded -> stringResource(R.string.feature_invoices_ui_settings_logo_uploaded)
    LogoMessage.Removed -> stringResource(R.string.feature_invoices_ui_settings_logo_removed)
    is LogoMessage.Refused -> when (message.problem) {
        FileProblem.NOT_ALLOWED -> stringResource(R.string.feature_invoices_ui_settings_logo_type)
        FileProblem.TOO_LARGE -> fileProblemText(FileProblem.TOO_LARGE, LOGO_UPLOAD_LIMIT_BYTES)
        else -> fileProblemText(message.problem)
    }

    is LogoMessage.Failed -> if (message.error == InvoicesError.TOO_LARGE) {
        fileProblemText(FileProblem.TOO_LARGE, LOGO_UPLOAD_LIMIT_BYTES)
    } else {
        invoicesErrorText(message.error, message.code, message.detail)
    }
}
