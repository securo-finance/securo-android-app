package com.usesecuro.feature.assets.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar

/**
 * A holding just archived leaves the list (Archived is hidden by default): this says where it went,
 * with an Undo, like a goal moved out of its tab. Shown once per [move].
 */
@Composable
internal fun ArchivedMoveMessage(
    move: ArchivedMove?,
    snackbarHostState: SnackbarHostState,
    onUndo: (assetId: String) -> Unit,
    onShown: (ArchivedMove) -> Unit,
) {
    val text = stringResource(R.string.feature_assets_ui_moved_to, stringResource(R.string.feature_assets_ui_archived))
    val undo = stringResource(R.string.feature_assets_ui_undo)
    val latestOnUndo by rememberUpdatedState(onUndo)
    val latestOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(move) {
        if (move != null) {
            val result = snackbarHostState.showSnackbar(text, SnackbarTone.Neutral, actionLabel = undo, icon = Icons.Rounded.Archive)
            if (result == SnackbarResult.ActionPerformed) latestOnUndo(move.assetId)
            latestOnShown(move)
        }
    }
}
