package com.usesecuro.core.ui.form

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.centeredScroll
import com.usesecuro.core.designsystem.theme.dims

/**
 * A form whose Save is pinned under the scrolling fields and rides above the keyboard, in the
 * thumb's reach: saving never needs closing the keyboard and scrolling past every option first.
 * Without [saveText] (a read-only workspace) the fields fill the screen. Delete and other rare
 * actions stay at the end of [content].
 *
 * The screen's padding already holds the navigation bar, which the keyboard's inset includes too.
 */
@Composable
fun PinnedSaveForm(
    saveText: String?,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    saveEnabled: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    maxWidth: Dp = MaterialTheme.dims.layout.formMaxWidth,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dims = MaterialTheme.dims
    Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .centeredScroll(scrollState, maxWidth)
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            content = content,
        )
        if (saveText != null) {
            PinnedSaveBar(saveText, onSave, saveEnabled, divided = scrollState.canScrollForward, maxWidth)
        }
    }
}

/** Save under the form. A line over it once the form scrolls under it, so the fields don't seem cut off. */
@Composable
private fun PinnedSaveBar(text: String, onSave: () -> Unit, enabled: Boolean, divided: Boolean, maxWidth: Dp) {
    val dims = MaterialTheme.dims
    Column(Modifier.fillMaxWidth()) {
        val lineAlpha by animateFloatAsState(if (divided) 1f else 0f, label = "pinnedSaveLine")
        HorizontalDivider(Modifier.alpha(lineAlpha))
        Button(
            onClick = onSave,
            // Always tappable: a tap with something missing shows what (a disabled button gave no reason).
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth()
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        ) {
            Text(text)
        }
    }
}
