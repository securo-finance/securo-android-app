package com.usesecuro.feature.onboarding.ui

import app.cash.turbine.test
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.onboarding.repositoryapi.ClientCertificateResult
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError
import com.usesecuro.feature.onboarding.testing.FakeOnboardingRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import org.junit.Test
import java.util.Locale

class OnboardingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeOnboardingRepository()
    private val files = FakeDocumentFiles().apply {
        put("content://alex.p12", "alex.p12", byteArrayOf(1, 2, 3))
        put("content://huge.p12", "huge.p12", ByteArray(256 * 1024 + 1))
    }
    private lateinit var viewModel: OnboardingViewModel

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        viewModel = OnboardingViewModel(repository, files)
    }

    private val state get() = viewModel.uiState.value

    private fun connectTo(input: String) {
        viewModel.onAction(OnboardingAction.ServerInputChanged(input))
        viewModel.onAction(OnboardingAction.Connect)
    }

    @Test
    fun insecureUrlShowsErrorAndStaysOnServerStep() {
        connectTo("http://securo.lan")

        assertEquals(OnboardingUiState.EnterServer("http://securo.lan", ServerUrlError.INSECURE_SCHEME), state)
    }

    @Test
    fun serverStepStaysUpAndLockedWhileConnecting() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.serverCheckGate = gate
        connectTo("securo.lan")

        assertEquals(OnboardingUiState.EnterServer("securo.lan", isConnecting = true), state)
        // Typing and a second Connect are ignored until the check ends.
        viewModel.onAction(OnboardingAction.ServerInputChanged("other.lan"))
        viewModel.onAction(OnboardingAction.Connect)
        assertEquals(OnboardingUiState.EnterServer("securo.lan", isConnecting = true), state)

        gate.complete(Unit)
        assertEquals(OnboardingUiState.Completed, state)
    }

    @Test
    fun existingServerIsSavedAndCompletes() = runTest {
        connectTo("securo.lan")

        assertEquals(OnboardingUiState.Completed, state)
        assertEquals("https://securo.lan/", repository.serverConfig.first()!!.baseUrl)
    }

    @Test
    fun untrustedServerFailsAndCanBeRetriedWithSameInput() {
        repository.nextServerCheckResult = ServerCheckResult.Failure(ConnectionError.UNTRUSTED_CERTIFICATE)
        connectTo("securo.lan")

        assertEquals(
            OnboardingUiState.EnterServer(
                "securo.lan",
                failure = OnboardingFailure.Connection(ConnectionError.UNTRUSTED_CERTIFICATE),
            ),
            state,
        )

        viewModel.onAction(OnboardingAction.Retry)
        assertEquals(OnboardingUiState.EnterServer("securo.lan"), state)
    }

    @Test
    fun freshServerAsksForFirstAccountWithLocaleCurrency() {
        repository.nextServerCheckResult = ServerCheckResult.Compatible(FakeOnboardingRepository.FreshServer)
        connectTo("securo.lan")

        assertEquals("USD", (state as OnboardingUiState.FirstRunSetup).form.currency)
    }

    @Test
    fun invalidAdminFormIsNotSent() {
        repository.nextServerCheckResult = ServerCheckResult.Compatible(FakeOnboardingRepository.FreshServer)
        connectTo("securo.lan")
        viewModel.onAction(
            OnboardingAction.AdminFormChanged(
                AdminForm(email = "not-an-email", password = "short", confirmPassword = "other", currency = "XYZ"),
            ),
        )
        viewModel.onAction(OnboardingAction.CreateAdmin)

        assertEquals(AdminFormError.entries.toSet(), (state as OnboardingUiState.FirstRunSetup).errors)
        assertTrue(repository.createdAdmins.isEmpty())
    }

    @Test
    fun validAdminFormCreatesAccountAndCompletes() {
        repository.nextServerCheckResult = ServerCheckResult.Compatible(FakeOnboardingRepository.FreshServer)
        connectTo("securo.lan")
        viewModel.onAction(
            OnboardingAction.AdminFormChanged(
                AdminForm(
                    name = " Alex ",
                    email = "alex@example.com",
                    password = "correct horse",
                    confirmPassword = "correct horse",
                    currency = "eur",
                ),
            ),
        )
        viewModel.onAction(OnboardingAction.CreateAdmin)

        assertEquals(OnboardingUiState.Completed, state)
        val request = repository.createdAdmins.single()
        assertEquals("Alex", request.name)
        assertEquals("EUR", request.currency)
        assertEquals("en", request.language)
    }

    @Test
    fun pickedCertificateFileAsksForPasswordThenImports() = runTest {
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://alex.p12"))
            assertTrue(expectMostRecentItem().awaitingPassword)

            viewModel.onAction(OnboardingAction.CertificatePasswordEntered("s3cret".toCharArray()))

            val imported = expectMostRecentItem()
            assertEquals(FakeOnboardingRepository.ImportedCertificate, imported.current)
            assertEquals(ClientCertificateMessage.IMPORTED, imported.message)
            assertEquals(listOf("s3cret"), repository.importPasswords)
        }
    }

    @Test
    fun wrongPasswordIsReported() = runTest {
        repository.nextImportResult = ClientCertificateResult.Invalid
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://alex.p12"))
            viewModel.onAction(OnboardingAction.CertificatePasswordEntered("wrong".toCharArray()))

            val state = expectMostRecentItem()
            assertEquals(ClientCertificateMessage.INVALID_FILE_OR_PASSWORD, state.message)
            assertEquals(null, state.current)
        }
    }

    @Test
    fun aFileTooLargeOrUnreadableIsRefusedWithoutAskingForAPassword() = runTest {
        files.problems["content://gone.p12"] = FileProblem.UNREADABLE
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://huge.p12"))
            val tooLarge = expectMostRecentItem()
            assertEquals(ClientCertificateMessage.INVALID_FILE_OR_PASSWORD, tooLarge.message)
            assertFalse(tooLarge.awaitingPassword)

            viewModel.onAction(OnboardingAction.ClientCertificateMessageShown)
            viewModel.onAction(OnboardingAction.CertificateFilePicked("content://gone.p12"))
            assertEquals(ClientCertificateMessage.INVALID_FILE_OR_PASSWORD, expectMostRecentItem().message)
            assertTrue(repository.importPasswords.isEmpty())
        }
    }

    @Test
    fun systemCertificateCanBeChosenAndRemoved() = runTest {
        viewModel.clientCertificate.test {
            viewModel.onAction(OnboardingAction.SystemCertificateChosen("alex-phone"))
            assertEquals(ClientCertificate.Source.SYSTEM, expectMostRecentItem().current?.source)

            viewModel.onAction(OnboardingAction.RemoveClientCertificate)
            val removed = expectMostRecentItem()
            assertEquals(null, removed.current)
            assertEquals(ClientCertificateMessage.REMOVED, removed.message)
        }
    }
}
