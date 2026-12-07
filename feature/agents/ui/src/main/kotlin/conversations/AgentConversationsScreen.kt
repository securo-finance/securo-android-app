package com.usesecuro.feature.agents.ui.conversations

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.agents.repositoryapi.Conversation
import com.usesecuro.feature.agents.ui.R
import com.usesecuro.feature.agents.ui.chat.messageRes

@Composable
internal fun AgentConversationsRoute(
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AgentConversationsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AgentConversationsScreen(uiState, viewModel::onAction, onOpen, onNew, onBack, modifier)
}

/** Past conversations, newest first; the ones with an answer not seen yet stand out with a dot. */
@Composable
internal fun AgentConversationsScreen(
    uiState: AgentConversationsUiState,
    onAction: (AgentConversationsAction) -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.error?.let { stringResource(it.messageRes) }
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_agents_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onAction(AgentConversationsAction.DismissError)
        }
    }
    uiState.confirmingDelete?.let { conversation ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_agents_ui_delete_title),
            text = stringResource(R.string.feature_agents_ui_delete_body, conversation.displayTitle()),
            confirmText = stringResource(R.string.feature_agents_ui_delete_confirm),
            onConfirm = { onAction(AgentConversationsAction.ConfirmDelete) },
            onDismiss = { onAction(AgentConversationsAction.CancelDelete) },
            destructive = true,
        )
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_agents_ui_history),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onNew) {
                        Icon(Icons.Rounded.AddComment, contentDescription = stringResource(R.string.feature_agents_ui_new_conversation))
                    }
                },
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        val conversations = uiState.conversations
        if (conversations == null) {
            ShimmerList(Modifier.padding(padding))
        } else {
            SecuroPullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { onAction(AgentConversationsAction.Refresh) },
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                if (conversations.isEmpty()) {
                    Box(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MaterialTheme.dims.spacing.xl),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = stringResource(R.string.feature_agents_ui_history_empty_title),
                            message = stringResource(R.string.feature_agents_ui_history_empty),
                            icon = rememberVectorPainter(Icons.Rounded.Forum),
                            actionText = stringResource(R.string.feature_agents_ui_new_conversation),
                            onAction = onNew,
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize().contentWidth()) {
                        items(conversations, key = { it.id }) { conversation ->
                            ConversationRow(
                                conversation = conversation,
                                unread = conversation.id in uiState.unread,
                                onOpen = { onOpen(conversation.id) },
                                onDelete = { onAction(AgentConversationsAction.AskDelete(conversation)) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    unread: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = dims.spacing.l, end = dims.spacing.xs, top = dims.spacing.m, bottom = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Box(Modifier.size(dims.spacing.s)) {
            if (unread) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(
                conversation.displayTitle(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (unread) FontWeight.SemiBold else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (conversation.updatedAtEpochMillis > 0) {
                Text(
                    DateUtils.getRelativeTimeSpanString(conversation.updatedAtEpochMillis).toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.feature_agents_ui_delete))
        }
    }
}

@Composable
private fun Conversation.displayTitle(): String = title ?: stringResource(R.string.feature_agents_ui_untitled)
