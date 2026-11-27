package com.usesecuro.feature.workspaces.ui.settings

import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettings
import com.usesecuro.feature.documentai.repositoryapi.LlmConnection

/** The document-reading settings form: which LLM connection, model and image mode read documents. */
internal data class DocumentAiSettingsUiState(
    val isLoading: Boolean = true,
    val loadError: Boolean = false,
    val connections: List<LlmConnection> = emptyList(),
    val connectionId: String? = null,
    val model: String = "",
    val vision: String = DocumentAiSettings.DEFAULT_VISION,
    /** A connection is currently saved (document reading is on). */
    val isConfigured: Boolean = false,
    val isWorking: Boolean = false,
    val messageRes: Int? = null,
) {
    val selectedConnection: LlmConnection? get() = connections.firstOrNull { it.id == connectionId }

    val canSave: Boolean get() = connectionId != null && !isWorking
}
