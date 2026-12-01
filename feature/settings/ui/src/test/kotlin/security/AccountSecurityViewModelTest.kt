package com.usesecuro.feature.settings.ui.security

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.settings.repositoryapi.AccessLogAction
import com.usesecuro.feature.settings.repositoryapi.AccessLogEntry
import com.usesecuro.feature.settings.repositoryapi.AccessLogPage
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountSecurityViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeSettingsRepository().apply {
        nextUserResult = SettingsResult.Success(SignedInUser("alex@example.com", false, pendingEmail = "alex.new@example.com"))
    }

    private fun entry(id: String) = AccessLogEntry(
        id = id,
        actorEmail = "admin@example.com",
        targetEmail = "alex@example.com",
        action = AccessLogAction.UPDATE,
        emailChange = null,
        otherChanges = emptyList(),
        reason = "Ticket",
        ip = null,
        atEpochMillis = 0,
    )

    @Test
    fun showsThePendingAddressAndTheFirstPage() = runTest {
        repository.accessLogPages = mapOf(1 to SettingsResult.Success(AccessLogPage(listOf(entry("a"), entry("b")), total = 3)))

        val state = AccountSecurityViewModel(repository).uiState.value

        assertEquals("alex.new@example.com", state.pendingEmail)
        assertEquals(listOf("a", "b"), state.entries.map { it.id })
        assertTrue(state.canLoadMore)
    }

    @Test
    fun loadMoreReadsTheNextPageWithoutRepeats() = runTest {
        repository.accessLogPages = mapOf(
            1 to SettingsResult.Success(AccessLogPage(listOf(entry("a"), entry("b")), total = 3)),
            // A newer entry pushed "b" onto page 2.
            2 to SettingsResult.Success(AccessLogPage(listOf(entry("b"), entry("c")), total = 4)),
        )
        val viewModel = AccountSecurityViewModel(repository)

        viewModel.loadMore()

        assertEquals(listOf(1, 2), repository.requestedLogPages)
        assertEquals(listOf("a", "b", "c"), viewModel.uiState.value.entries.map { it.id })
        assertTrue(viewModel.uiState.value.canLoadMore)
    }

    @Test
    fun anOlderServerHasNoLog() = runTest {
        repository.accessLogPages = mapOf(1 to SettingsResult.Success(null))

        val state = AccountSecurityViewModel(repository).uiState.value

        assertFalse(state.logSupported)
        assertFalse(state.canLoadMore)
    }

    @Test
    fun acceptingSendsTheAddressShown() = runTest {
        val viewModel = AccountSecurityViewModel(repository)

        viewModel.accept()

        assertEquals(listOf("alex.new@example.com"), repository.acceptedEmails)
        val state = viewModel.uiState.value
        assertEquals("alex.new@example.com", state.email)
        assertNull(state.pendingEmail)
        assertEquals(AccountSecurityMessage.Accepted("alex.new@example.com"), state.message)
    }

    @Test
    fun aReplacedRequestShowsTheNewAddressInstead() = runTest {
        val viewModel = AccountSecurityViewModel(repository)
        repository.nextAcceptResult = SettingsResult.Failure(SettingsError.REJECTED)
        repository.nextUserResult = SettingsResult.Success(SignedInUser("alex@example.com", false, pendingEmail = "other@example.com"))

        viewModel.accept()

        assertEquals("other@example.com", viewModel.uiState.value.pendingEmail)
        assertEquals(AccountSecurityMessage.Replaced, viewModel.uiState.value.message)
    }

    @Test
    fun aWithdrawnRequestGoesAway() = runTest {
        val viewModel = AccountSecurityViewModel(repository)
        repository.nextAcceptResult = SettingsResult.Failure(SettingsError.REJECTED)
        repository.nextUserResult = SettingsResult.Success(SignedInUser("alex@example.com", false))

        viewModel.accept()

        assertNull(viewModel.uiState.value.pendingEmail)
        assertEquals(AccountSecurityMessage.Withdrawn, viewModel.uiState.value.message)
    }

    @Test
    fun aTakenAddressIsUnavailable() = runTest {
        val viewModel = AccountSecurityViewModel(repository)
        repository.nextAcceptResult = SettingsResult.Failure(SettingsError.REJECTED)

        viewModel.accept()

        assertEquals("alex.new@example.com", viewModel.uiState.value.pendingEmail)
        assertEquals(AccountSecurityMessage.Unavailable, viewModel.uiState.value.message)
    }

    @Test
    fun decliningKeepsTheAddress() = runTest {
        val viewModel = AccountSecurityViewModel(repository)

        viewModel.decline()

        assertEquals(1, repository.declined)
        assertNull(viewModel.uiState.value.pendingEmail)
        assertEquals("alex@example.com", viewModel.uiState.value.email)
        assertEquals(AccountSecurityMessage.Declined, viewModel.uiState.value.message)
    }

    @Test
    fun anOfflineAnswerChangesNothing() = runTest {
        val viewModel = AccountSecurityViewModel(repository)
        repository.nextDeclineResult = SettingsResult.Failure(SettingsError.OFFLINE)

        viewModel.decline()

        assertEquals("alex.new@example.com", viewModel.uiState.value.pendingEmail)
        assertEquals(AccountSecurityMessage.Failed(SettingsError.OFFLINE), viewModel.uiState.value.message)
    }
}
