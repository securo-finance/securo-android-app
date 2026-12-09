package com.usesecuro.core.ui.form

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.ui.R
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
 * With [missing] (the labels of required fields still empty), a tap says "Still needed: …" right
 * above Save instead of saving, like [SaveButton]: the reason shows where the eye already is.
 *
 * The screen's padding already holds the navigation bar, which the keyboard's inset includes too.
 */
@Composable
fun PinnedSaveForm(
    saveText: String?,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    missing: List<String> = emptyList(),
    saveEnabled: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    maxWidth: Dp = MaterialTheme.dims.layout.formMaxWidth,
    /** The save landed: Save's label turns into a check ([SaveLabel]) while the form holds. */
    saved: Boolean = false,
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
            PinnedSaveBar(saveText, onSave, saveEnabled, missing, divided = scrollState.canScrollForward, maxWidth, saved)
        }
    }
}

/** Save under the form. A line over it once the form scrolls under it, so the fields don't seem cut off. */
@Composable
private fun PinnedSaveBar(
    text: String,
    onSave: () -> Unit,
    enabled: Boolean,
    missing: List<String>,
    divided: Boolean,
    maxWidth: Dp,
    saved: Boolean,
) {
    val dims = MaterialTheme.dims
    var tried by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        val lineAlpha by animateFloatAsState(if (divided) 1f else 0f, label = "pinnedSaveLine")
        HorizontalDivider(Modifier.alpha(lineAlpha))
        AnimatedVisibility(tried && missing.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Text(
                stringResource(R.string.core_ui_form_still_needed, missing.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentWidth()
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .padding(start = dims.spacing.l, end = dims.spacing.l, top = dims.spacing.m)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Button(
            onClick = { if (missing.isEmpty()) onSave() else tried = true },
            // Always tappable: a tap with something missing shows what (a disabled button gave no reason).
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth()
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        ) {
            SaveLabel(text, saved)
        }
    }
}
