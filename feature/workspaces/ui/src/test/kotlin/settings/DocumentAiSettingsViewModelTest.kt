package com.usesecuro.feature.workspaces.ui.settings

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettings
import com.usesecuro.feature.documentai.repositoryapi.LlmConnection
import com.usesecuro.feature.documentai.testing.FakeDocumentAiRepository
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DocumentAiSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentAiRepository()

    private fun viewModel() = DocumentAiSettingsViewModel(repository)

    @Test
    fun loadsConnectionsAndTheSavedSettings() = runTest {
        repository.connections = listOf(LlmConnection("c1", "OpenAI", "openai", "gpt-4o", isDefault = true, hasApiKey = true))
        repository.currentSettings = DocumentAiSettings("c1", "gpt-4o", "auto")
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("c1"), state.connections.map { it.id })
        assertEquals("c1", state.connectionId)
        assertEquals("gpt-4o", state.model)
        assertTrue(state.isConfigured)
    }

    @Test
    fun savingSendsTheChosenConnectionModelAndVision() = runTest {
        repository.connections = listOf(LlmConnection("c1", "OpenAI", "openai", null, isDefault = false, hasApiKey = true))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.selectConnection("c1")
        viewModel.setModel("gpt-4o")
        viewModel.setVision("yes")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(DocumentAiSettings("c1", "gpt-4o", "yes"), repository.savedSettings.single())
        assertTrue(viewModel.uiState.value.isConfigured)
    }

    @Test
    fun turningOffResetsTheSettings() = runTest {
        repository.currentSettings = DocumentAiSettings("c1", "gpt-4o", "auto")
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.turnOff()
        advanceUntilIdle()

        assertEquals(1, repository.resetCount)
        assertFalse(viewModel.uiState.value.isConfigured)
    }
}
