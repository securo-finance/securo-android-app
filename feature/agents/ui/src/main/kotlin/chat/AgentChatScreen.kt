package com.usesecuro.feature.agents.ui.chat

import android.Manifest
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.usesecuro.core.ui.permission.PermissionDialogs
import com.usesecuro.core.ui.permission.rememberPermissionState
import com.usesecuro.feature.agents.ui.chat.voice.MicButton
import com.usesecuro.feature.agents.ui.chat.voice.VoicePhase
import com.usesecuro.feature.agents.ui.chat.voice.VoiceRow
import com.usesecuro.feature.agents.ui.chat.voice.messageRes
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment
import com.usesecuro.feature.agents.ui.R
import com.usesecuro.feature.agents.ui.chat.attach.AttachProblem
import com.usesecuro.feature.agents.ui.chat.attach.AttachSheet
import com.usesecuro.feature.agents.ui.chat.attach.AttachSource
import com.usesecuro.feature.agents.ui.chat.attach.PendingFiles
import com.usesecuro.feature.agents.ui.chat.attach.messageRes
import kotlinx.coroutines.launch

@Composable
internal fun AgentChatRoute(
    conversationId: String?,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AgentChatViewModel = hiltViewModel<AgentChatViewModel, AgentChatViewModel.Factory>(
        key = conversationId ?: NEW_CONVERSATION_KEY,
        creationCallback = { factory -> factory.create(conversationId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val attach = { uris: List<Uri> -> if (uris.isNotEmpty()) viewModel.onAction(AgentChatAction.Attach(uris.map(Uri::toString))) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(OutgoingAttachment.MAX_FILES)) { attach(it) }
    val pdfs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { attach(it) }
    // Where the camera writes, kept across the app being stopped while the camera is open.
    var photoTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val target = photoTarget
        photoTarget = null
        if (taken && target != null) attach(listOf(target.toUri()))
    }
    val microphone = rememberPermissionState(Manifest.permission.RECORD_AUDIO) { granted ->
        if (granted) viewModel.onAction(AgentChatAction.StartVoice)
    }
    PermissionDialogs(
        microphone,
        title = stringResource(R.string.feature_agents_ui_voice_permission_title),
        rationale = stringResource(R.string.feature_agents_ui_voice_permission_rationale),
    )
    // Leaving the app mid-sentence keeps what was said: it becomes text, like tapping done.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAction(AgentChatAction.StopVoice) }
    AgentChatScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onSpeak = { if (microphone.isGranted) viewModel.onAction(AgentChatAction.StartVoice) else microphone.request() },
        onBack = onBack,
        onOpenHistory = onOpenHistory,
        onPickFiles = { source ->
            try {
                when (source) {
                    AttachSource.GALLERY -> gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    AttachSource.PDF -> pdfs.launch(arrayOf(OutgoingAttachment.PDF_MEDIA_TYPE))
                    AttachSource.CAMERA -> scope.launch {
                        val target = viewModel.cameraTarget()
                        if (target == null) {
                            viewModel.onAction(AgentChatAction.ReportAttachProblem(AttachProblem.UNREADABLE))
                            return@launch
                        }
                        photoTarget = target
                        try {
                            camera.launch(target.toUri())
                        } catch (_: ActivityNotFoundException) {
                            viewModel.onAction(AgentChatAction.ReportAttachProblem(AttachProblem.NO_CAMERA))
                        }
                    }
                }
            } catch (_: ActivityNotFoundException) {
                viewModel.onAction(AgentChatAction.ReportAttachProblem(AttachProblem.UNREADABLE))
            }
        },
        modifier = modifier,
    )
}

/**
 * The chat: the person's questions in bubbles at the end side, the agent's answers as plain text
 * across the width (an answer is read, not chatted at), newest at the bottom by the field. While
 * the agent works, a line says what it is doing and Send turns into Stop, in the same place.
 */
@Composable
internal fun AgentChatScreen(
    uiState: AgentChatUiState,
    onAction: (AgentChatAction) -> Unit,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
    onPickFiles: (AttachSource) -> Unit = {},
    onSpeak: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val voiceProblemText = uiState.voiceProblem?.let { stringResource(it.messageRes) }
    LaunchedEffect(voiceProblemText) {
        if (voiceProblemText != null) {
            snackbarHostState.showSnackbar(voiceProblemText, SnackbarTone.Error)
            onAction(AgentChatAction.DismissVoiceProblem)
        }
    }
    val memoryNoticeText = uiState.memoryNotice?.let { stringResource(it.messageRes) }
    LaunchedEffect(memoryNoticeText) {
        if (memoryNoticeText != null) {
            snackbarHostState.showSnackbar(memoryNoticeText, SnackbarTone.Error)
            onAction(AgentChatAction.DismissMemoryNotice)
        }
    }
    val attachProblemText = uiState.attachProblem?.let { stringResource(it.messageRes) }
    LaunchedEffect(attachProblemText) {
        if (attachProblemText != null) {
            snackbarHostState.showSnackbar(attachProblemText, SnackbarTone.Error)
            onAction(AgentChatAction.DismissAttachProblem)
        }
    }
    val errorText = uiState.error?.let { error ->
        uiState.errorMessage?.takeIf { error == AgentsError.SERVER_ERROR }
            ?: if (uiState.errorFromApply && error == AgentsError.SERVER_ERROR) {
                stringResource(R.string.feature_agents_ui_proposal_apply_failed)
            } else {
                stringResource(error.messageRes)
            }
    }
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_agents_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onAction(AgentChatAction.DismissError)
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = uiState.agent?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.feature_agents_ui_title),
                onBack = onBack,
                actions = {
                    if (!uiState.isNewConversation && uiState.agent != null) {
                        IconButton(onClick = { onAction(AgentChatAction.NewConversation) }, enabled = !uiState.isWorking) {
                            Icon(Icons.Rounded.AddComment, contentDescription = stringResource(R.string.feature_agents_ui_new_conversation))
                        }
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Rounded.History, contentDescription = stringResource(R.string.feature_agents_ui_history))
                    }
                },
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding(),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    uiState.isLoading -> ShimmerList()
                    uiState.blocked != null -> Blocked(uiState.blocked, onRetry = { onAction(AgentChatAction.Retry) })
                    uiState.isNewConversation -> Welcome(uiState.agent?.description, onAsk = { onAction(AgentChatAction.Ask(it)) })
                    else -> Conversation(uiState, onCard = onAction)
                }
            }
            if (uiState.agent != null) Composer(uiState, onAction, onPickFiles, onSpeak)
        }
    }
}

@Composable
private fun Conversation(uiState: AgentChatUiState, onCard: (AgentChatAction) -> Unit) {
    val dims = MaterialTheme.dims
    val listState = rememberLazyListState()
    // Reversed, the list starts at its bottom and stays there as an answer grows; scrolled up to
    // read, it stays put instead of being pulled down.
    val items = remember(uiState.messages) { uiState.messages.asReversed() }
    LazyColumn(
        state = listState,
        reverseLayout = true,
        modifier = Modifier.fillMaxSize().contentWidth(),
        contentPadding = PaddingValues(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l, Alignment.Bottom),
    ) {
        uiState.answer?.let { answer -> item(key = STREAMING_KEY) { StreamingBubble(answer, uiState.proposals, onCard) } }
        items(items, key = { it.id }) { message -> MessageBubble(message, uiState.proposals, onCard, uiState.thumbnails) }
    }
}

/** An empty chat: what the agent is for, and a few questions to start with one tap. */
@Composable
private fun Welcome(description: String?, onAsk: (String) -> Unit) {
    val dims = MaterialTheme.dims
    val suggestions = listOf(
        stringResource(R.string.feature_agents_ui_suggestion_spending),
        stringResource(R.string.feature_agents_ui_suggestion_expenses),
        stringResource(R.string.feature_agents_ui_suggestion_budgets),
    )
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .contentWidth()
            .padding(dims.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)) {
            Icon(
                Icons.Rounded.SmartToy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(dims.spacing.l),
            )
        }
        Text(
            stringResource(R.string.feature_agents_ui_welcome_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            description ?: stringResource(R.string.feature_agents_ui_welcome_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Column(
            Modifier.padding(top = dims.spacing.s),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            suggestions.forEach { suggestion ->
                SuggestionChip(onClick = { onAsk(suggestion) }, label = { Text(suggestion) }, shape = CircleShape)
            }
        }
    }
}

@Composable
private fun Blocked(error: AgentsError, onRetry: () -> Unit) {
    val dims = MaterialTheme.dims
    val canRetry = error in RETRYABLE
    Box(Modifier.fillMaxSize().padding(dims.spacing.xl), contentAlignment = Alignment.Center) {
        EmptyState(
            title = when (error) {
                AgentsError.NO_AGENT -> stringResource(R.string.feature_agents_ui_no_agent_title)
                AgentsError.UNAVAILABLE -> stringResource(R.string.feature_agents_ui_unavailable_title)
                else -> null
            },
            message = stringResource(error.messageRes),
            icon = rememberVectorPainter(Icons.Rounded.SmartToy),
            actionText = if (canRetry) stringResource(R.string.feature_agents_ui_retry) else null,
            onAction = if (canRetry) onRetry else null,
        )
    }
}

/**
 * The field and Send, which turns into Stop while the agent answers. The paperclip at its start
 * attaches a photo or PDF; what is attached waits above the field, where it can still be taken back.
 */
@Composable
private fun Composer(
    uiState: AgentChatUiState,
    onAction: (AgentChatAction) -> Unit,
    onPickFiles: (AttachSource) -> Unit,
    onSpeak: () -> Unit,
) {
    val dims = MaterialTheme.dims
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) {
        AttachSheet(
            onPick = { source ->
                choosing = false
                onPickFiles(source)
            },
            onDismiss = { choosing = false },
        )
    }
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = dims.spacing.none) {
        Column(
            Modifier
                .fillMaxWidth()
                .contentWidth()
                .navigationBarsPadding(),
        ) {
            if (uiState.files.isNotEmpty() || uiState.preparing > 0) {
                PendingFiles(
                    files = uiState.files,
                    preparing = uiState.preparing,
                    thumbnails = uiState.thumbnails,
                    onRemove = { onAction(AgentChatAction.Detach(it)) },
                    // Starts under the paperclip's glyph, so the files line up with what added them.
                    modifier = Modifier.padding(start = dims.spacing.l, end = dims.spacing.l, top = dims.spacing.s),
                )
            }
            VoiceHaptics(uiState.voice.phase)
            if (uiState.voice.isBusy) {
                VoiceRow(
                    voice = uiState.voice,
                    onStop = { onAction(AgentChatAction.StopVoice) },
                    onCancel = { onAction(AgentChatAction.CancelVoice) },
                )
            } else {
                ComposerRow(uiState, onAction, onAttach = { choosing = true }, onSpeak = onSpeak)
            }
        }
    }
}

@Composable
private fun ComposerRow(
    uiState: AgentChatUiState,
    onAction: (AgentChatAction) -> Unit,
    onAttach: () -> Unit,
    onSpeak: () -> Unit,
) {
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = dims.spacing.xs, end = dims.spacing.s, top = dims.spacing.s, bottom = dims.spacing.s),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        Box(Modifier.padding(bottom = dims.spacing.xs)) {
            IconButton(onClick = onAttach, enabled = uiState.canAttach && !uiState.isWorking) {
                Icon(Icons.Rounded.AttachFile, contentDescription = stringResource(R.string.feature_agents_ui_attach))
            }
        }
        SecuroTextField(
            value = uiState.draft,
            onValueChange = { onAction(AgentChatAction.Draft(it)) },
            modifier = Modifier.weight(1f),
            placeholder = { Text(stringResource(R.string.feature_agents_ui_placeholder)) },
            maxLines = COMPOSER_MAX_LINES,
            shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
            // Inside the field, as keyboards place it: speaking is another way to fill it, and what is
            // said lands here to be read before Send.
            trailingIcon = if (uiState.voice.available) {
                { MicButton(onClick = onSpeak) }
            } else {
                null
            },
        )
        Box(Modifier.padding(start = dims.spacing.xs, bottom = dims.spacing.xs)) {
            if (uiState.isWorking) {
                FilledTonalIconButton(onClick = { onAction(AgentChatAction.Stop) }) {
                    Icon(Icons.Rounded.Stop, contentDescription = stringResource(R.string.feature_agents_ui_stop))
                }
            } else {
                FilledIconButton(onClick = { onAction(AgentChatAction.Send) }, enabled = uiState.canSend) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.feature_agents_ui_send))
                }
            }
        }
    }
}

/** A light tick when the microphone opens and when it closes: the screen may not be looked at. */
@Composable
private fun VoiceHaptics(phase: VoicePhase) {
    val haptics = LocalHapticFeedback.current
    var previous by remember { mutableStateOf(phase) }
    LaunchedEffect(phase) {
        when {
            phase == VoicePhase.RECORDING -> haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
            previous == VoicePhase.RECORDING -> haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
        }
        previous = phase
    }
}

internal val AgentsError.messageRes: Int
    get() = when (this) {
        AgentsError.OFFLINE -> R.string.feature_agents_ui_error_offline
        AgentsError.UNTRUSTED_CERTIFICATE -> R.string.feature_agents_ui_error_certificate
        AgentsError.SERVER_ERROR, AgentsError.STOPPED -> R.string.feature_agents_ui_error_server
        AgentsError.READ_ONLY -> R.string.feature_agents_ui_error_read_only
        AgentsError.NO_AGENT -> R.string.feature_agents_ui_no_agent
        AgentsError.LIMITED -> R.string.feature_agents_ui_error_limited
        AgentsError.UNAVAILABLE -> R.string.feature_agents_ui_unavailable
    }

private val RETRYABLE = setOf(AgentsError.OFFLINE, AgentsError.SERVER_ERROR, AgentsError.UNTRUSTED_CERTIFICATE, AgentsError.LIMITED)
private const val NEW_CONVERSATION_KEY = "agent-chat-new"
private const val STREAMING_KEY = "streaming"
private const val COMPOSER_MAX_LINES = 5
