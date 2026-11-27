package com.usesecuro.feature.workspaces.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.documentai.repositoryapi.LlmConnection

@PreviewLightDark
@LargeTextPreview
@Composable
private fun DocumentAiSettingsScreenPreview() {
    SecuroTheme {
        DocumentAiSettingsScreen(
            uiState = DocumentAiSettingsUiState(
                isLoading = false,
                connections = listOf(
                    LlmConnection("c1", "OpenAI", "openai", "gpt-4o", isDefault = true, hasApiKey = true),
                    LlmConnection("c2", "Local Ollama", "ollama", "llama3.2-vision", isDefault = false, hasApiKey = false),
                ),
                connectionId = "c1",
                model = "gpt-4o",
                vision = "auto",
                isConfigured = true,
            ),
            actions = DocumentAiSettingsActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun DocumentAiSettingsNoConnectionsPreview() {
    SecuroTheme {
        DocumentAiSettingsScreen(
            uiState = DocumentAiSettingsUiState(isLoading = false),
            actions = DocumentAiSettingsActions(),
            onBack = {},
        )
    }
}
