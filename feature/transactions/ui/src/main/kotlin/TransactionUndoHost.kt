package com.usesecuro.feature.transactions.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.SnackbarDuration
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SecuroSnackbarVisuals
import com.usesecuro.core.ui.snackbar.SnackbarCard
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.common.network.di.ApplicationScope
import com.usesecuro.core.designsystem.theme.SecuroTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The app's "Transaction deleted · Undo" snackbar, shown over whichever screen the form closed to
 * (the list, Home, an account, a search), so every place a transaction opens from offers the same
 * way back. The app shell places it above the section bar. When it goes without Undo (time out or
 * swiped away), the delete happens.
 */
@Composable
fun TransactionUndoHost(
    modifier: Modifier = Modifier,
    viewModel: TransactionUndoViewModel = hiltViewModel(),
) {
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    TransactionUndoSnackbar(
        pending = pending,
        onUndo = viewModel::undo,
        onGone = viewModel::commit,
        modifier = modifier,
    )
}

/** Holds the pending delete for [TransactionUndoHost]; the delete itself runs on the app's scope. */
@HiltViewModel
class TransactionUndoViewModel @Inject internal constructor(
    private val pendingDelete: PendingTransactionDelete,
    /** The delete outlives the screen that showed the snackbar. */
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    val pending: StateFlow<PendingDelete?> = pendingDelete.pending

    fun undo(delete: PendingDelete) = pendingDelete.undo(delete)

    fun commit(delete: PendingDelete) {
        appScope.launch { pendingDelete.commit(delete) }
    }
}

@Composable
internal fun TransactionUndoSnackbar(
    pending: PendingDelete?,
    onUndo: (PendingDelete) -> Unit,
    onGone: (PendingDelete) -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = remember { SnackbarHostState() }
    val message = stringResource(deletedMessage(pending?.isTransfer == true))
    val undo = stringResource(R.string.feature_transactions_ui_undo)
    val currentOnUndo by rememberUpdatedState(onUndo)
    val currentOnGone by rememberUpdatedState(onGone)
    // A new delete replaces the snackbar (the previous one was already deleted for real).
    LaunchedEffect(pending) {
        val delete = pending ?: return@LaunchedEffect
        // Long: the time the accessibility settings ask for, so nobody loses the way back.
        val result = host.showSnackbar(
            SecuroSnackbarVisuals(message, actionLabel = undo, duration = SnackbarDuration.Long, icon = Icons.Rounded.DeleteOutline),
        )
        if (result == SnackbarResult.ActionPerformed) currentOnUndo(delete) else currentOnGone(delete)
    }
    SecuroSnackbarHost(host, modifier)
}

@StringRes
private fun deletedMessage(isTransfer: Boolean): Int =
    if (isTransfer) R.string.feature_transactions_ui_deleted_transfer_undo else R.string.feature_transactions_ui_deleted_undo

@PreviewLightDark
@Composable
private fun TransactionUndoSnackbarPreview() {
    SecuroTheme {
        SnackbarCard(
            message = stringResource(deletedMessage(isTransfer = false)),
            icon = Icons.Rounded.DeleteOutline,
            actionLabel = stringResource(R.string.feature_transactions_ui_undo),
        )
    }
}
