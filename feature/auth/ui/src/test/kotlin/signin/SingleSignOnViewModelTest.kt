package com.usesecuro.feature.auth.ui.signin

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.SingleSignOnReturn
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.auth.ui.sso.SingleSignOnReturns
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class SingleSignOnViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAuthRepository().apply {
        options = PROVIDER_ONLY
        canOffer = false
    }
    private val returns = SingleSignOnReturns()
    private val viewModel by lazy { SignInViewModel(repository, returns) }

    private fun ReceiveTurbine<SignInUiState>.credentials() = expectMostRecentItem().step as SignInStep.Credentials

    @Test
    fun theButtonOpensTheProvidersPageOnce() = runTest {
        viewModel.uiState.test {
            assertEquals(PROVIDER_ONLY, expectMostRecentItem().options)

            viewModel.onAction(SignInAction.StartSingleSignOn)
            assertEquals(repository.singleSignOnUrl, expectMostRecentItem().singleSignOnUrl)

            viewModel.onAction(SignInAction.SingleSignOnOpened(opened = true))
            val state = expectMostRecentItem()
            assertNull(state.singleSignOnUrl)
            assertEquals(SignInStep.Credentials(), state.step)
        }
    }

    @Test
    fun comingBackWithACodeSignsIn() = runTest {
        viewModel.uiState.test {
            returns.offer(CODE)

            assertEquals(listOf<SingleSignOnReturn>(CODE), repository.singleSignOnReturns)
            assertEquals(SessionState.SignedIn, repository.sessionStateFlow.value)
            assertNull(returns.pending.value)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Android closed the app meanwhile: the return arrives before the screen does. */
    @Test
    fun aReturnWaitsForTheScreen() = runTest {
        returns.offer(CODE)

        viewModel.uiState.test { cancelAndIgnoreRemainingEvents() }

        assertEquals(SessionState.SignedIn, repository.sessionStateFlow.value)
    }

    @Test
    fun givingUpInTheBrowserShowsNoError() = runTest {
        viewModel.uiState.test {
            repository.nextSingleSignOnResult = null
            returns.offer(SingleSignOnReturn.Canceled)

            assertEquals(SignInStep.Credentials(), credentials())
        }
    }

    @Test
    fun aRefusalAndAFailureAreExplained() = runTest {
        viewModel.uiState.test {
            repository.nextSingleSignOnResult = SignInResult.SingleSignOnRefused
            returns.offer(SingleSignOnReturn.Refused)
            assertEquals(SignInError.SSO_REFUSED, credentials().error)

            repository.nextSingleSignOnResult = SignInResult.SingleSignOnFailed
            returns.offer(CODE)
            assertEquals(SignInError.SSO_FAILED, credentials().error)

            // Starting again clears it.
            viewModel.onAction(SignInAction.StartSingleSignOn)
            assertNull(credentials().error)
        }
    }

    @Test
    fun aDeviceWithoutABrowserIsTold() = runTest {
        viewModel.uiState.test {
            viewModel.onAction(SignInAction.StartSingleSignOn)
            viewModel.onAction(SignInAction.SingleSignOnOpened(opened = false))

            assertEquals(SignInError.NO_BROWSER, credentials().error)
        }
    }

    @Test
    fun aSlowServerGetsThePasswordFormUntilItAnswers() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.optionsGate = gate
        viewModel.uiState.test {
            assertNull(awaitItem().options)
            testScheduler.advanceTimeBy(2_000)
            assertEquals(SignInOptions(), expectMostRecentItem().options)

            gate.complete(Unit)
            assertEquals(PROVIDER_ONLY, expectMostRecentItem().options)
        }
    }

    @Test
    fun anUnreachableServerIsAskedAgainWhenTheScreenReturns() = runTest {
        repository.options = null
        viewModel.uiState.test {
            assertEquals(SignInOptions(), expectMostRecentItem().options)

            repository.options = PROVIDER_ONLY
            viewModel.onAction(SignInAction.Resumed)
            assertEquals(PROVIDER_ONLY, expectMostRecentItem().options)
        }
    }

    @Test
    fun passwordsTurnedOffMeanwhileShowTheProvider() = runTest {
        repository.options = SignInOptions()
        viewModel.uiState.test {
            repository.options = PROVIDER_ONLY
            repository.nextSignInResult = SignInResult.LocalAuthDisabled
            viewModel.onAction(SignInAction.EmailChanged("alex@example.com"))
            viewModel.onAction(SignInAction.PasswordChanged("secret"))
            viewModel.onAction(SignInAction.SubmitCredentials)

            val state = expectMostRecentItem()
            assertEquals(PROVIDER_ONLY, state.options)
            assertEquals(SignInError.SSO_ONLY, (state.step as SignInStep.Credentials).error)
        }
    }

    private companion object {
        val CODE = SingleSignOnReturn.Code("one-time")
        val PROVIDER_ONLY = SignInOptions(password = false, singleSignOnProvider = "Authentik")
    }
}
