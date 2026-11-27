package com.usesecuro.core.ui.form

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.ui.R

/**
 * A form's full-width Save that stays tappable while something is [missing] (the fields' labels):
 * the tap then says "Still needed: Category, Monthly limit" above it instead of saving. A disabled
 * Save gave no reason. [enabled] is for saving in progress only.
 */
@Composable
fun ColumnScope.SaveButton(
    text: String,
    missing: List<String>,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var tried by rememberSaveable { mutableStateOf(false) }
    if (tried && missing.isNotEmpty()) {
        Text(
            stringResource(R.string.core_ui_form_still_needed, missing.joinToString(", ")),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Button(
        onClick = {
            if (missing.isEmpty()) onSave() else tried = true
        },
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(text)
    }
}
