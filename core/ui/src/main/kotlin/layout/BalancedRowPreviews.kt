package com.usesecuro.core.ui.layout

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.theme.SecuroTheme

@Composable
private fun Figure(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@PreviewLightDark
@Preview(fontScale = 2f, widthDp = 320)
@Composable
private fun BalancedRowPreview() {
    SecuroTheme {
        Surface {
            BalancedRow(horizontalSpacing = 12.dp, verticalSpacing = 8.dp) {
                Figure("MEMBERS", "3")
                Figure("ACCOUNTS", "12")
                Figure("TRANSACTIONS", "1,284")
                Figure("CREATED", "Mar 4, 2025")
            }
        }
    }
}
