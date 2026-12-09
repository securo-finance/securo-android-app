package com.usesecuro.core.ui.month

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import kotlinx.datetime.LocalDate

private val SampleMonth = LocalDate(2026, 9, 1)

@PreviewLightDark
@Composable
private fun MonthPillPreview() {
    SecuroTheme {
        MonthPill(month = SampleMonth, onClick = {})
    }
}

@PreviewLightDark
@Composable
private fun MonthPagerPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            MonthPager(
                month = SampleMonth,
                lastMonth = SampleMonth,
                onMonthChange = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dims.chart.donutMaxWidth),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("September 2026", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** The month strip over a month, in the frame that slides it away while Home is read down. */
@PreviewLightDark
@Composable
private fun HidingHeaderPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val state = rememberHidingHeaderState()
            HidingHeader(
                state = state,
                enabled = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(dims.chart.donutMaxWidth),
                header = { MonthStrip(months = listOf(SampleMonth), selected = SampleMonth, onSelect = {}) },
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("September 2026", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun MonthPagePlaceholderPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(dims.chart.donutMaxWidth),
            ) {
                MonthPagePlaceholder()
            }
        }
    }
}
