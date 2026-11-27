package com.usesecuro.core.ui.calculator

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import java.math.BigDecimal

@PreviewLightDark
@Composable
private fun CalculatorButtonPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Row(Modifier.padding(dims.spacing.s)) {
                CalculatorButton(onClick = {})
                CalculatorButton(onClick = {}, enabled = false)
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun CalculatorSheetPreview() {
    SecuroTheme {
        CalculatorSheet(initial = BigDecimal("230.50"), onResult = {}, onDismiss = {})
    }
}
