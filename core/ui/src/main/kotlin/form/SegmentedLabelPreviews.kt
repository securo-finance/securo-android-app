package com.usesecuro.core.ui.form

import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SegmentedLabelPreview() {
    SecuroTheme {
        SingleChoiceSegmentedButtonRow {
            listOf("Person", "Unternehmen", "Nicht angegeben").forEachIndexed { index, label ->
                SegmentedButton(
                    selected = index == 2,
                    onClick = {},
                    shape = SegmentedButtonDefaults.itemShape(index, 3),
                ) { SegmentedLabel(label) }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ChecklessSegmentColorsPreview() {
    SecuroTheme {
        Surface {
            SingleChoiceSegmentedButtonRow {
                listOf("Budgets", "Agenda", "Goals", "Invoices").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = index == 0,
                        onClick = {},
                        shape = SegmentedButtonDefaults.itemShape(index, 4),
                        colors = checklessSegmentColors(),
                        icon = {},
                    ) { SegmentedLabel(label) }
                }
            }
        }
    }
}
