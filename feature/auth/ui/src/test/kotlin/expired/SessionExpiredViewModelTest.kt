package com.usesecuro.feature.auth.ui.expired

import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.SessionRenewal
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.auth.ui.signin.SignInError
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

    /** The fingerprint worked on an account with two-step verification: the code is next. */
    private fun atTheCodeStep(): SessionExpiredViewModel {
        repository.nextRenewal = SessionRenewal.CodeRequired(TwoFactorChallenge("tmp"))
        return viewModel().apply {
            onAction(SessionExpiredAction.Continue)
            onAction(SessionExpiredAction.Authenticated(repository.cipher))
        }
    }

    @Test
    fun twoStepAccountsTypeOnlyTheCodeAfterTheFingerprint() {
        val viewModel = atTheCodeStep()
        assertEquals("", viewModel.uiState.value.codeStep?.code)
        assertEquals(SessionState.Expired, repository.sessionStateFlow.value)

        viewModel.onAction(SessionExpiredAction.CodeChanged("123 456"))

        assertEquals(listOf("123456"), repository.verifiedCodes)
        assertEquals(SessionState.SignedIn, repository.sessionStateFlow.value)
        // The next time the session expires starts from the fingerprint.
        assertEquals(SessionExpiredUiState(), viewModel.uiState.value)
    }

    @Test
    fun aWrongCodeClearsTheFieldAndKeepsTheStep() {
        val viewModel = atTheCodeStep()
        repository.nextVerifyResult = SignInResult.InvalidCode

        viewModel.onAction(SessionExpiredAction.CodeChanged("000000"))

        assertEquals("", viewModel.uiState.value.codeStep?.code)
        assertEquals(SignInError.INVALID_CODE, viewModel.uiState.value.codeStep?.error)
        assertEquals(SessionState.Expired, repository.sessionStateFlow.value)

        repository.nextVerifyResult = SignInResult.Authenticated
        viewModel.onAction(SessionExpiredAction.CodeChanged("123456"))
        assertEquals(SessionState.SignedIn, repository.sessionStateFlow.value)
    }

    @Test
    fun aCodeStepThatTimedOutGoesBackToTheFingerprint() {
        val viewModel = atTheCodeStep()
        repository.nextVerifyResult = SignInResult.ChallengeExpired

        viewModel.onAction(SessionExpiredAction.CodeChanged("123456"))

        assertNull(viewModel.uiState.value.codeStep)
        assertTrue(viewModel.uiState.value.codeTimedOut)
        assertEquals(SessionState.Expired, repository.sessionStateFlow.value)
    }

    @Test
    fun rotatingTheScreenKeepsTheCodeBeingTyped() {
        val viewModel = atTheCodeStep()
        viewModel.onAction(SessionExpiredAction.CodeChanged("123"))

        // What the screen sends each time it opens.
        viewModel.onAction(SessionExpiredAction.Continue)

        assertEquals("123", viewModel.uiState.value.codeStep?.code)
        assertNull(viewModel.uiState.value.pendingCipher)
    }

    @Test
    fun signInWithPasswordLeavesTheCodeStep() {
        val viewModel = atTheCodeStep()

        viewModel.onAction(SessionExpiredAction.SignInWithPassword)

        assertEquals(SessionExpiredUiState(), viewModel.uiState.value)
        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), repository.sessionStateFlow.value)
    }

    @Test
    fun signInWithPasswordEndsTheExpiredSession() {
        viewModel().onAction(SessionExpiredAction.SignInWithPassword)

        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), repository.sessionStateFlow.value)
    }
}
