package com.usesecuro.feature.invoices.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.feature.invoices.ui.R

/** The places the list leads to besides an invoice: recurring agreements, products, settings. */
private class InvoiceTool(val icon: Painter, val label: String, val onClick: () -> Unit)

@Composable
private fun invoiceTools(actions: InvoicesActions): List<InvoiceTool> = listOf(
    InvoiceTool(
        painterResource(SecuroIcons.Repeat),
        stringResource(R.string.feature_invoices_ui_schedules_title),
        actions.onSchedules,
    ),
    InvoiceTool(
        rememberVectorPainter(Icons.Rounded.Inventory2),
        stringResource(R.string.feature_invoices_ui_products_title),
        actions.onProducts,
    ),
    // The gear, like every other settings entry: the sliders are the filter glyph (Tune).
    InvoiceTool(
        rememberVectorPainter(Icons.Rounded.Settings),
        stringResource(R.string.feature_invoices_ui_settings_title),
        actions.onSettings,
    ),
)

/** The tools as icons in the screen's own top bar. */
@Composable
internal fun InvoiceToolButtons(actions: InvoicesActions) {
    invoiceTools(actions).forEach { tool ->
        IconButton(onClick = tool.onClick) { Icon(tool.icon, contentDescription = tool.label) }
    }
}

/**
 * The tools as a menu beside the receivable/payable switch, when the list is a pane under Plan's
 * bar: one button leaves the switch its width, and each entry is named, not only drawn.
 */
@Composable
internal fun InvoiceToolsMenu(actions: InvoicesActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.feature_invoices_ui_more_actions))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
            CappedFontScale {
                invoiceTools(actions).forEach { tool ->
                    DropdownMenuItem(
                        text = { Text(tool.label) },
                        leadingIcon = { Icon(tool.icon, contentDescription = null) },
                        onClick = {
                            expanded = false
                            tool.onClick()
                        },
                    )
                }
            }
        }
    }
}
