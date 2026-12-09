package com.usesecuro.feature.agents.ui.chat

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.Transcription
import com.usesecuro.feature.agents.testing.FakeAgentsRepository
import com.usesecuro.feature.agents.ui.chat.attach.FakeChatFiles
import com.usesecuro.feature.agents.ui.chat.voice.FakeVoiceRecorder
import com.usesecuro.feature.agents.ui.chat.voice.VoicePhase
import com.usesecuro.feature.agents.ui.chat.voice.VoiceProblem
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AgentChatVoiceTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAgentsRepository().apply { voiceInput = true }
    private val recorder = FakeVoiceRecorder()

    private fun viewModel() = AgentChatViewModel(null, repository, FakeChatFiles(), recorder)

    private fun TestScope.record(viewModel: AgentChatViewModel, seconds: Int = 3) {
        viewModel.onAction(AgentChatAction.StartVoice)
        advanceTimeBy(seconds * MILLIS_PER_SECOND + 1)
        runCurrent()
    }

    @Test
    fun theMicrophoneShowsOnlyWhenTheWorkspaceHasVoiceOn() = runTest {
        assertTrue(viewModel().uiState.value.voice.available)

        repository.voiceInput = false
        assertFalse(viewModel().uiState.value.voice.available)
    }

    @Test
    fun aSpokenMessageJoinsWhatWasTypedToBeReadBeforeSending() = runTest {
        repository.transcription = Transcription.Text("on restaurants this month?")
        val viewModel = viewModel()
        viewModel.onAction(AgentChatAction.Draft("How much did I spend  "))

        record(viewModel)
        val recording = viewModel.uiState.value
        assertEquals(VoicePhase.RECORDING, recording.voice.phase)
        assertEquals(3, recording.voice.seconds)
        assertFalse(recording.canSend)

        viewModel.onAction(AgentChatAction.StopVoice)

        val state = viewModel.uiState.value
        assertEquals("How much did I spend on restaurants this month?", state.draft)
        assertEquals(VoicePhase.IDLE, state.voice.phase)
        assertEquals(listOf(64 to Transcription.MEDIA_TYPE), repository.clips)
        // Nothing goes out until the person reads it and taps Send.
        assertTrue(repository.sent.isEmpty())
    }

    @Test
    fun silenceSaysNothingWasHeardAndLeavesTheFieldAlone() = runTest {
        repository.transcription = Transcription.Text("  ")
        val viewModel = viewModel()
        viewModel.onAction(AgentChatAction.Draft("Hi"))

        record(viewModel)
        viewModel.onAction(AgentChatAction.StopVoice)

        assertEquals("Hi", viewModel.uiState.value.draft)
        assertEquals(VoiceProblem.EMPTY, viewModel.uiState.value.voiceProblem)
    }

    @Test
    fun aClipWithNoAudioIsNotSent() = runTest {
        recorder.clip = null
        val viewModel = viewModel()

        record(viewModel)
        viewModel.onAction(AgentChatAction.StopVoice)

        assertTrue(repository.clips.isEmpty())
        assertEquals(VoiceProblem.EMPTY, viewModel.uiState.value.voiceProblem)
    }

    @Test
    fun aBusyMicrophoneIsSaid() = runTest {
        recorder.opens = false
        val viewModel = viewModel()

        viewModel.onAction(AgentChatAction.StartVoice)

        assertEquals(VoicePhase.IDLE, viewModel.uiState.value.voice.phase)
        assertEquals(VoiceProblem.NO_MICROPHONE, viewModel.uiState.value.voiceProblem)
    }

    @Test
    fun voiceTurnedOffOnTheWebTakesTheMicrophoneAway() = runTest {
        repository.transcription = Transcription.Failed(AgentsError.UNAVAILABLE)
        val viewModel = viewModel()

        record(viewModel)
        viewModel.onAction(AgentChatAction.StopVoice)

        assertFalse(viewModel.uiState.value.voice.available)
        assertEquals(VoiceProblem.OFF, viewModel.uiState.value.voiceProblem)
    }

    @Test
    fun theServersReasonIsShownWhenItGivesOne() = runTest {
        repository.transcription = Transcription.Failed(AgentsError.SERVER_ERROR, "Audio is too long")
        val viewModel = viewModel()

        record(viewModel)
        viewModel.onAction(AgentChatAction.StopVoice)

        val state = viewModel.uiState.value
        assertNull(state.voiceProblem)
        assertEquals("Audio is too long", state.errorMessage)
    }

    @Test
    fun discardingThrowsTheClipAway() = runTest {
        val viewModel = viewModel()

        record(viewModel)
        viewModel.onAction(AgentChatAction.CancelVoice)

        assertEquals(VoicePhase.IDLE, viewModel.uiState.value.voice.phase)
        assertEquals(1, recorder.cancelled)
        assertTrue(repository.clips.isEmpty())
    }

    @Test
    fun aRecordingStopsItselfAtTwoMinutes() = runTest {
        repository.transcription = Transcription.Text("long story")
        val viewModel = viewModel()

        record(viewModel, seconds = Transcription.MAX_SECONDS)

        assertEquals(VoicePhase.IDLE, viewModel.uiState.value.voice.phase)
        assertEquals("long story", viewModel.uiState.value.draft)
        assertEquals(1, repository.clips.size)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
