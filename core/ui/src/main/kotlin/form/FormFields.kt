package com.usesecuro.core.ui.form

import com.usesecuro.core.designsystem.theme.CappedFontScale
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.usesecuro.core.ui.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Immutable
data class DropdownOption(val id: String, val label: String)

/** A read-only field that opens a menu of [options]; the shared select of forms. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropdownField(
    label: String,
    selectedId: String?,
    options: List<DropdownOption>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier
    ) {
        SecuroTextField(
            value = options.firstOrNull { it.id == selectedId }?.label.orEmpty(),
            onValueChange = {},
            readOnly = true,
            // A select shows one line; a long choice scrolls instead of growing the field.
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            enabled = enabled,
            isError = isError,
            supportingText = supportingText,
            modifier = Modifier.fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
            CappedFontScale {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            onSelect(option.id)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

/**
 * A date field that opens the Material date picker. With [onClear], an empty value is allowed
 * (e.g. an optional end date) and the picker offers "Clear".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    value: LocalDate?,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClear: (() -> Unit)? = null,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
) {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    var open by rememberSaveable { mutableStateOf(false) }
    val text = value?.toJavaLocalDate()?.format(formatter).orEmpty()
    Box(modifier) {
        SecuroTextField(
            value = text,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            isError = isError,
            supportingText = supportingText,
            modifier = Modifier.fillMaxWidth(),
        )
        // The read-only field swallows taps; this transparent layer opens the picker instead. It is
        // what screen readers land on, so it says what the field is (and its date), also when empty.
        if (enabled) {
            Box(
                Modifier.matchParentSize()
                    .selectable(selected = false, role = Role.Button, onClick = { open = true })
                    .semantics {
                        contentDescription = label
                        if (text.isNotEmpty()) stateDescription = text
                    }
            )
        }
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value?.toJavaLocalDate()?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onChange(
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                                .toKotlinLocalDate()
                        )
                    }
                    open = false
                }) { CappedFontScale { Text(stringResource(R.string.core_ui_ok)) } }
            },
            dismissButton = {
                if (onClear != null) {
                    TextButton(onClick = {
                        onClear()
                        open = false
                    }) { CappedFontScale { Text(stringResource(R.string.core_ui_clear)) } }
                } else {
                    TextButton(onClick = {
                        open = false
                    }) { CappedFontScale { Text(stringResource(R.string.core_ui_cancel)) } }
                }
            },
        ) { CappedFontScale { DatePicker(state = state) } }
    }
}
