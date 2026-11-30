package com.usesecuro.feature.notifications.ui.settings

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationPreference
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError
import com.usesecuro.feature.notifications.repositoryapi.PreferencesResult
import com.usesecuro.feature.notifications.testing.FakeNotificationsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class NotificationSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeNotificationsRepository().apply {
        nextPreferences = PreferencesResult.Success(
            listOf(
                NotificationPreference(NotificationKind.BUDGET_THRESHOLD, enabled = true),
                NotificationPreference(NotificationKind.BACKUP_FAILED, enabled = false),
            ),
        )
    }

    private fun loaded(viewModel: NotificationSettingsViewModel) = viewModel.uiState.value as NotificationSettingsUiState.Loaded

    @Test
    fun loadsTheKindsTheWorkspaceOffers() {
        val viewModel = NotificationSettingsViewModel(repository)

        assertEquals(listOf(true, false), loaded(viewModel).preferences.map { it.enabled })
    }

    @Test
    fun aSwitchMovesAndIsSaved() {
        val viewModel = NotificationSettingsViewModel(repository)

        viewModel.setEnabled(NotificationKind.BACKUP_FAILED, enabled = true)

        assertEquals(listOf(true, true), loaded(viewModel).preferences.map { it.enabled })
        assertEquals(listOf(NotificationKind.BACKUP_FAILED to true), repository.preferenceChanges)
    }

    @Test
    fun aRefusedSwitchMovesBackAndSaysWhy() {
        repository.nextPreferenceError = NotificationsError.OFFLINE
        val viewModel = NotificationSettingsViewModel(repository)

        viewModel.setEnabled(NotificationKind.BUDGET_THRESHOLD, enabled = false)

        val state = loaded(viewModel)
        assertEquals(true, state.preferences.first().enabled)
        assertEquals(NotificationsError.OFFLINE, state.error)

        viewModel.dismissError()
        assertNull(loaded(viewModel).error)
    }

    @Test
    fun anOlderServerOrAFailureSaySo() {
        repository.nextPreferences = PreferencesResult.Unsupported
        assertEquals(NotificationSettingsUiState.Unsupported, NotificationSettingsViewModel(repository).uiState.value)

        repository.nextPreferences = PreferencesResult.Failure(NotificationsError.SERVER_ERROR)
        val viewModel = NotificationSettingsViewModel(repository)
        assertEquals(NotificationSettingsUiState.Failed(NotificationsError.SERVER_ERROR), viewModel.uiState.value)

        repository.nextPreferences = PreferencesResult.Success(emptyList())
        viewModel.load()
        assertEquals(NotificationSettingsUiState.Loaded(emptyList()), viewModel.uiState.value)
    }
}
