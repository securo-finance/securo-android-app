package com.usesecuro.feature.auth.ui.expired

import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.SessionRenewal
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SessionExpiredViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAuthRepository().apply { sessionStateFlow.value = SessionState.Expired }

    private fun viewModel() = SessionExpiredViewModel(repository)

    @Test
    fun continueAsksForTheFingerprintThenRenews() {
        val viewModel = viewModel()
        viewModel.onAction(SessionExpiredAction.Continue)
        assertSame(repository.cipher, viewModel.uiState.value.pendingCipher)

        viewModel.onAction(SessionExpiredAction.Authenticated(repository.cipher))

        assertEquals(SessionState.SignedIn, repository.sessionStateFlow.value)
        assertNull(viewModel.uiState.value.pendingCipher)
    }

    @Test
    fun offlineKeepsTheSessionExpiredToTryAgain() {
        repository.nextRenewal = SessionRenewal.Failed(AuthError.UNREACHABLE)
        val viewModel = viewModel()
        viewModel.onAction(SessionExpiredAction.Continue)
        viewModel.onAction(SessionExpiredAction.Authenticated(repository.cipher))

        assertEquals(AuthError.UNREACHABLE, viewModel.uiState.value.error)
        assertEquals(SessionState.Expired, repository.sessionStateFlow.value)
    }

    @Test
    fun changedPasswordSendsToSignIn() {
        repository.nextRenewal = SessionRenewal.SignInRequired
        val viewModel = viewModel()
        viewModel.onAction(SessionExpiredAction.Continue)
        viewModel.onAction(SessionExpiredAction.Authenticated(repository.cipher))

        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), repository.sessionStateFlow.value)
    }

    @Test
    fun aFailedPromptIsShownAndCanBeRetried() {
        val viewModel = viewModel()
        viewModel.onAction(SessionExpiredAction.Continue)
        viewModel.onAction(SessionExpiredAction.NotAuthenticated(failed = true))

        assertTrue(viewModel.uiState.value.failed)
        viewModel.onAction(SessionExpiredAction.Continue)
        assertSame(repository.cipher, viewModel.uiState.value.pendingCipher)
    }

    @Test
    fun signInWithPasswordEndsTheExpiredSession() {
        viewModel().onAction(SessionExpiredAction.SignInWithPassword)

        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), repository.sessionStateFlow.value)
    }
}
