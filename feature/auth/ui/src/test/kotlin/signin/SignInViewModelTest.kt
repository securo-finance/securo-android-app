package com.usesecuro.feature.auth.ui.signin

import com.usesecuro.feature.auth.repositoryapi.MAX_FINGERPRINT_OFFER_SKIPS
import app.cash.turbine.test
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.auth.repositoryapi.PasswordRecoveryResult
import com.usesecuro.feature.auth.repositoryapi.RegistrationAvailability
import com.usesecuro.feature.auth.repositoryapi.RegistrationResult
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.auth.ui.sso.SingleSignOnReturns
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale

class SignInViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAuthRepository()
    private val viewModel by lazy { SignInViewModel(repository, SingleSignOnReturns()) }

    private fun signIn(email: String = "alex@example.com", password: String = "secret") {
        viewModel.onAction(SignInAction.EmailChanged(email))
        viewModel.onAction(SignInAction.PasswordChanged(password))
        viewModel.onAction(SignInAction.SubmitCredentials)
    }

    @Test
    fun wrongPasswordKeepsEmailAndClearsPassword() = runTest {
        viewModel.uiState.test {
            repository.nextSignInResult = SignInResult.InvalidCredentials
            signIn()

            val step = expectMostRecentItem().step as SignInStep.Credentials
            assertEquals("alex@example.com", step.email)
            assertEquals("", step.password)
            assertEquals(SignInError.INVALID_CREDENTIALS, step.error)
        }
    }

    @Test
    fun trimsEmailBeforeSending() = runTest {
        viewModel.uiState.test {
            signIn(email = "  alex@example.com ")
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals("alex@example.com" to "secret", repository.signIns.single())
    }

    @Test
    fun aMalformedEmailIsNeverSent() = runTest {
        viewModel.uiState.test {
            signIn(email = "alex@example")
            val step = expectMostRecentItem().step as SignInStep.Credentials
            assertFalse(step.canSubmit)
            assertFalse(step.isSubmitting)
        }
        assertTrue(repository.signIns.isEmpty())
    }

    @Test
    fun totpCodeIsSubmittedAutomaticallyAtSixDigits() = runTest {
        viewModel.uiState.test {
            repository.nextSignInResult = SignInResult.TwoFactorRequired(TwoFactorChallenge("tmp"))
            signIn()
            assertTrue(expectMostRecentItem().step is SignInStep.TwoFactor)

            viewModel.onAction(SignInAction.CodeChanged("12 34-56"))

            assertEquals(listOf("123456"), repository.verifiedCodes)
            // Offered here too, saying that the code will still be asked for.
            assertEquals(SignInStep.OfferFingerprint(needsCode = true), expectMostRecentItem().step)
        }
    }

    @Test
    fun wrongCodeClearsTheCode() = runTest {
        viewModel.uiState.test {
            repository.nextSignInResult = SignInResult.TwoFactorRequired(TwoFactorChallenge("tmp"))
            repository.nextVerifyResult = SignInResult.InvalidCode
            signIn()
            viewModel.onAction(SignInAction.CodeChanged("000000"))

            val step = expectMostRecentItem().step as SignInStep.TwoFactor
            assertEquals("", step.code)
            assertEquals(SignInError.INVALID_CODE, step.error)
        }
    }

    @Test
    fun expiredChallengeReturnsToCredentials() = runTest {
        viewModel.uiState.test {
            repository.nextSignInResult = SignInResult.TwoFactorRequired(TwoFactorChallenge("tmp"))
            repository.nextVerifyResult = SignInResult.ChallengeExpired
            signIn()
            viewModel.onAction(SignInAction.CodeChanged("123456"))

            assertEquals(
                SignInStep.Credentials(error = SignInError.CODE_EXPIRED),
                expectMostRecentItem().step
            )
        }
    }

    @Test
    fun fingerprintIsTurnedOnWithTheAuthenticatedCipher() = runTest {
        viewModel.uiState.test {
            signIn()
            viewModel.onAction(SignInAction.EnableFingerprint)
            val pending = (expectMostRecentItem().step as SignInStep.OfferFingerprint).pendingCipher
            assertSame(repository.cipher, pending)

            viewModel.onAction(SignInAction.FingerprintAuthenticated(repository.cipher))

            assertEquals(SignInStep.Finishing, expectMostRecentItem().step)
            assertSame(repository.cipher, repository.completedWith.single())
        }
    }

    @Test
    fun cancelingBiometricPromptKeepsTheOffer() = runTest {
        viewModel.uiState.test {
            signIn()
            viewModel.onAction(SignInAction.EnableFingerprint)
            viewModel.onAction(SignInAction.FingerprintNotAuthenticated(failed = false))

            assertEquals(SignInStep.OfferFingerprint(), expectMostRecentItem().step)
            assertTrue(repository.completedWith.isEmpty())
        }
    }

    @Test
    fun skippingFingerprintStoresWithoutCipher() = runTest {
        viewModel.uiState.test {
            signIn()
            viewModel.onAction(SignInAction.SkipFingerprint)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(null), repository.completedWith)
        assertEquals(1, repository.declinedOffers)
    }

    @Test
    fun theOfferStopsAfterThreeNotNows() = runTest {
        repository.declinedOffers = MAX_FINGERPRINT_OFFER_SKIPS
        viewModel.uiState.test {
            signIn()
            assertEquals(SignInStep.Finishing, expectMostRecentItem().step)
        }
        assertEquals(listOf(null), repository.completedWith)
    }

    @Test
    fun noOfferWhenItCannotRenewTheSession() = runTest {
        // No biometrics or screen lock.
        repository.canOffer = false
        viewModel.uiState.test {
            signIn()
            assertEquals(SignInStep.Finishing, expectMostRecentItem().step)
        }
        assertEquals(listOf(null), repository.completedWith)
    }

    @Test
    fun expiredSessionNoticeShowsUntilUserSignsIn() = runTest {
        repository.sessionStateFlow.value = SessionState.SignedOut(SignOutReason.EXPIRED)
        viewModel.uiState.test {
            assertEquals(SignOutReason.EXPIRED, expectMostRecentItem().notice)

            repository.nextSignInResult = SignInResult.InvalidCredentials
            signIn()
            assertNull(expectMostRecentItem().notice)
        }
    }

    private fun openRegistration(form: RegistrationForm) {
        viewModel.onAction(SignInAction.OpenRegistration)
        viewModel.onAction(SignInAction.RegistrationChanged(form))
        viewModel.onAction(SignInAction.SubmitRegistration)
    }

    private val validForm = RegistrationForm(
        email = " alex@example.com ",
        password = "correct horse",
        confirmPassword = "correct horse",
        currency = "BRL",
    )

    @Test
    fun createAccountIsOfferedOnlyWhenServerAllowsIt() = runTest {
        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().canRegister)
        }
    }

    @Test
    fun createAccountIsHiddenWhenServerDisallowsIt() = runTest {
        repository.registration = RegistrationAvailability.DISABLED
        viewModel.uiState.test {
            assertEquals(false, expectMostRecentItem().canRegister)
            viewModel.onAction(SignInAction.OpenRegistration)
            // Nothing changes, so nothing new is emitted.
            assertTrue(viewModel.uiState.value.step is SignInStep.Credentials)
        }
    }

    @Test
    fun invalidRegistrationFormIsNotSent() = runTest {
        viewModel.uiState.test {
            openRegistration(
                RegistrationForm(
                    email = "nope",
                    password = "short",
                    confirmPassword = "x",
                    currency = "XYZ"
                )
            )

            val step = expectMostRecentItem().step as SignInStep.Register
            assertEquals(RegistrationFormError.entries.toSet(), step.formErrors)
            assertTrue(repository.registrations.isEmpty())
        }
    }

    @Test
    fun registrationSignsIntoTheNewAccount() = runTest {
        viewModel.uiState.test {
            openRegistration(validForm)

            assertTrue(expectMostRecentItem().step is SignInStep.OfferFingerprint)
            val request = repository.registrations.single()
            assertEquals("alex@example.com", request.email)
            assertEquals("BRL", request.currency)
            assertEquals("alex@example.com" to "correct horse", repository.signIns.single())
        }
    }

    @Test
    fun registrationOffersServerCurrenciesAndPicksLocalOne() = runTest {
        Locale.setDefault(Locale.forLanguageTag("pt-BR"))
        repository.currencies = listOf(
            SupportedCurrency("USD", "$", "US Dollar", ""),
            SupportedCurrency("BRL", "R$", "Real Brasileiro", ""),
        )
        viewModel.uiState.test {
            viewModel.onAction(SignInAction.OpenRegistration)

            val step = expectMostRecentItem().step as SignInStep.Register
            assertEquals(listOf("USD", "BRL"), step.currencies.map { it.code })
            assertEquals("BRL", step.form.currency)
        }
    }

    @Test
    fun unsupportedLocalCurrencyFallsBackToServersFirst() = runTest {
        Locale.setDefault(Locale.JAPAN)
        repository.currencies = listOf(
            SupportedCurrency("EUR", "€", "Euro", ""),
            SupportedCurrency("USD", "$", "US Dollar", "")
        )
        viewModel.uiState.test {
            viewModel.onAction(SignInAction.OpenRegistration)

            assertEquals("EUR", (expectMostRecentItem().step as SignInStep.Register).form.currency)
        }
    }

    @Test
    fun currencyOutsideServerListIsRejected() = runTest {
        repository.currencies = listOf(SupportedCurrency("USD", "$", "US Dollar", ""))
        viewModel.uiState.test {
            openRegistration(validForm.copy(currency = "BRL"))

            val step = expectMostRecentItem().step as SignInStep.Register
            assertEquals(setOf(RegistrationFormError.INVALID_CURRENCY), step.formErrors)
            assertTrue(repository.registrations.isEmpty())
        }
    }

    @Test
    fun takenEmailStaysOnTheForm() = runTest {
        repository.nextRegistrationResult = RegistrationResult.EmailAlreadyRegistered
        viewModel.uiState.test {
            openRegistration(validForm)

            val step = expectMostRecentItem().step as SignInStep.Register
            assertEquals(SignInError.EMAIL_ALREADY_REGISTERED, step.error)
            assertTrue(repository.signIns.isEmpty())
        }
    }

    @Test
    fun serverPasswordPolicyMessageIsShown() = runTest {
        repository.nextRegistrationResult =
            RegistrationResult.InvalidPassword("Password must contain a digit")
        viewModel.uiState.test {
            openRegistration(validForm)

            val step = expectMostRecentItem().step as SignInStep.Register
            assertEquals(SignInError.PASSWORD_REJECTED, step.error)
            assertEquals("Password must contain a digit", step.serverMessage)
        }
    }

    @Test
    fun registrationTurnedOffMeanwhileReturnsToSignIn() = runTest {
        repository.nextRegistrationResult = RegistrationResult.Disabled
        viewModel.uiState.test {
            openRegistration(validForm)

            val state = expectMostRecentItem()
            assertEquals(
                SignInStep.Credentials(
                    email = "alex@example.com",
                    error = SignInError.REGISTRATION_DISABLED
                ), state.step
            )
            assertEquals(false, state.canRegister)
        }
    }

    @Test
    fun backFromRegistrationKeepsEmail() = runTest {
        viewModel.uiState.test {
            viewModel.onAction(SignInAction.EmailChanged("alex@example.com"))
            viewModel.onAction(SignInAction.OpenRegistration)
            viewModel.onAction(SignInAction.BackToCredentials)

            assertEquals(
                SignInStep.Credentials(email = "alex@example.com"),
                expectMostRecentItem().step
            )
        }
    }

    @Test
    fun createAccountWaitsForValidEmailAndBothPasswords() {
        val filled = RegistrationForm(
            email = "alex@example.com",
            password = "a",
            confirmPassword = "b",
        )
        assertTrue(SignInStep.Register(filled).canSubmit)
        assertFalse(SignInStep.Register(filled.copy(email = "alex@example")).canSubmit)
        assertFalse(SignInStep.Register(filled.copy(password = "")).canSubmit)
        assertFalse(SignInStep.Register(filled.copy(confirmPassword = "")).canSubmit)
        assertFalse(SignInStep.Register(filled, isSubmitting = true).canSubmit)
    }

    @Test
    fun showsServerHost() = runTest {
        viewModel.uiState.test {
            assertEquals("securo.lan", expectMostRecentItem().serverHost)
        }
    }
    private fun requestPasswordReset(email: String = "alex@example.com") {
        viewModel.onAction(SignInAction.OpenForgotPassword)
        viewModel.onAction(SignInAction.ForgotPasswordEmailChanged(email))
        viewModel.onAction(SignInAction.SubmitForgotPassword)
    }

    @Test
    fun forgotPasswordIsHiddenOnServersThatCantSendTheEmail() = runTest {
        repository.passwordRecovery = false
        viewModel.uiState.test {
            viewModel.onAction(SignInAction.OpenForgotPassword)

            val state = expectMostRecentItem()
            assertFalse(state.canRecoverPassword)
            assertTrue(state.step is SignInStep.Credentials)
        }
    }

    @Test
    fun forgotPasswordStartsWithTheTypedEmail() = runTest {
        viewModel.uiState.test {
            viewModel.onAction(SignInAction.EmailChanged("alex@example.com"))
            viewModel.onAction(SignInAction.OpenForgotPassword)

            val state = expectMostRecentItem()
            assertTrue(state.canRecoverPassword)
            assertEquals(SignInStep.ForgotPassword(email = "alex@example.com"), state.step)
        }
    }

    @Test
    fun sendingTheLinkConfirmsWithoutSayingWhetherTheAccountExists() = runTest {
        viewModel.uiState.test {
            requestPasswordReset(email = "  alex@example.com ")

            val step = expectMostRecentItem().step as SignInStep.ForgotPassword
            assertEquals("alex@example.com", step.sentTo)
            assertNull(step.error)
            assertEquals(listOf("alex@example.com"), repository.passwordResetRequests)
        }
    }

    @Test
    fun anInvalidEmailIsNotSent() = runTest {
        viewModel.uiState.test {
            requestPasswordReset(email = "not-an-email")

            val step = expectMostRecentItem().step as SignInStep.ForgotPassword
            assertFalse(step.canSubmit)
            assertTrue(repository.passwordResetRequests.isEmpty())
        }
    }

    @Test
    fun aServerWithoutEmailSaysSoAndStopsOfferingIt() = runTest {
        repository.nextPasswordRecoveryResult = PasswordRecoveryResult.NotEnabled
        viewModel.uiState.test {
            requestPasswordReset()

            val state = expectMostRecentItem()
            val step = state.step as SignInStep.ForgotPassword
            assertEquals(SignInError.RECOVERY_NOT_ENABLED, step.error)
            assertNull(step.sentTo)
            assertFalse(state.canRecoverPassword)
        }
    }

    @Test
    fun passwordResetFailuresKeepTheFormWithAnError() = runTest {
        viewModel.uiState.test {
            repository.nextPasswordRecoveryResult = PasswordRecoveryResult.TooManyAttempts(3600)
            requestPasswordReset()
            assertEquals(SignInError.RECOVERY_RATE_LIMITED, (expectMostRecentItem().step as SignInStep.ForgotPassword).error)

            repository.nextPasswordRecoveryResult = PasswordRecoveryResult.LocalAuthDisabled
            viewModel.onAction(SignInAction.SubmitForgotPassword)
            assertEquals(SignInError.SSO_ONLY, (expectMostRecentItem().step as SignInStep.ForgotPassword).error)
        }
    }

    @Test
    fun backFromForgotPasswordKeepsTheEmail() = runTest {
        viewModel.uiState.test {
            requestPasswordReset()
            viewModel.onAction(SignInAction.BackToCredentials)

            assertEquals(SignInStep.Credentials(email = "alex@example.com"), expectMostRecentItem().step)
        }
    }
}
