package com.usesecuro.core.ui.layout

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun ScrollToTopOnReselectPreview() {
    SecuroTheme {
        CompositionLocalProvider(LocalSectionReselections provides remember { SectionReselections() }) {
            val state = rememberLazyListState()
            ScrollToTopOnReselect(state)
            LazyColumn(state = state) {
                items(PREVIEW_ROWS) { SectionHeading("Row ${it + 1}") }
            }
        }
    }
}

private const val PREVIEW_ROWS = 20
