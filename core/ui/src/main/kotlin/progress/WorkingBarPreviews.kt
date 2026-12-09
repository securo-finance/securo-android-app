package com.usesecuro.core.ui.progress

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

/** Over the content's top edge: the text below stays where it was without the bar. */
@PreviewLightDark
@Composable
private fun WorkingBarPreview() {
    SecuroTheme {
        Surface {
            Box(Modifier.fillMaxWidth()) {
                Text("Balance", Modifier.padding(MaterialTheme.dims.spacing.l))
                WorkingBar(working = true, modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    }
}
