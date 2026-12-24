package com.usesecuro.feature.onboarding.ui

import app.cash.turbine.test
import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.connectivity.LocalNetworkAccess
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.onboarding.repositoryapi.ClientCertificateResult
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.onboarding.testing.FakeOnboardingRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import org.junit.Test
import java.util.Locale
import java.util.Optional

private val TODAY = DayClock { LocalDate(2026, 12, 14) }

class OnboardingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeOnboardingRepository()
    private val auth = FakeAuthRepository()

    /** Whether Android blocks the address, as on Android 17 without the permission. */
    private var blocksLocalNetwork = false
    private val localNetwork = LocalNetworkAccess { blocksLocalNetwork }
    private val files = FakeDocumentFiles().apply {
        put("content://alex.p12", "alex.p12", byteArrayOf(1, 2, 3))
        put("content://huge.p12", "huge.p12", ByteArray(256 * 1024 + 1))
    }
    private lateinit var viewModel: OnboardingViewModel

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        viewModel = OnboardingViewModel(repository, files, DefaultServer(null), Optional.empty(), TODAY, auth, localNetwork)
    }

    private val state get() = viewModel.uiState.value

    private fun connectTo(input: String) {
        viewModel.onAction(OnboardingAction.ServerInputChanged(input))
        viewModel.onAction(OnboardingAction.Connect)
    }

    private fun withDefaultServer(value: String = "https://homolog.usesecuro.com") =
        OnboardingViewModel(repository, files, DefaultServer.from(value), Optional.empty(), TODAY, auth, localNetwork)

    @Test
    fun localServerAsksForThePermissionInsteadOfTimingOut() {
        blocksLocalNetwork = true
        // What the person would get after the wait if the app connected anyway.
        repository.nextServerCheckResult = ServerCheckResult.Failure(ConnectionError.TIMEOUT)

        connectTo("securo.home.example")

        assertEquals(OnboardingUiState.EnterServer(input = "securo.home.example", localNetworkRequests = 1), state)
        // Refused, and Connect again: it is explained again.
        viewModel.onAction(OnboardingAction.Connect)
        assertEquals(2, (state as OnboardingUiState.EnterServer).localNetworkRequests)
    }

    @Test
    fun connectingAgainWithThePermissionGoesOn() = runTest {
        blocksLocalNetwork = true
        connectTo("192.168.1.10")

        blocksLocalNetwork = false
        viewModel.onAction(OnboardingAction.Connect)

        assertEquals(OnboardingUiState.Completed, state)
        assertEquals("https://192.168.1.10/", repository.serverConfig.first()!!.baseUrl)
    }

    @Test
    fun anotherAddressClearsThePermissionNotice() {
        blocksLocalNetwork = true
        connectTo("192.168.1.10")

        viewModel.onAction(OnboardingAction.ServerInputChanged("securo.example.com"))

        assertEquals(OnboardingUiState.EnterServer(input = "securo.example.com"), state)
    }

    @Test
    fun buildWithoutDefaultServerOpensOnAddressStep() {
        assertEquals(OnboardingUiState.EnterServer(), state)
        // Nothing to go back to.
        viewModel.onAction(OnboardingAction.BackToWelcome)
        assertEquals(OnboardingUiState.EnterServer(), state)
    }

    @Test
    fun blankOrInvalidDefaultServerMeansNone() {
        assertEquals(null, DefaultServer.from("").url)
        assertEquals(null, DefaultServer.from("http://insecure.lan").url)
        assertEquals("https://homolog.usesecuro.com/", DefaultServer.from("https://homolog.usesecuro.com").url?.value)
    }

    @Test
    fun buildWithDefaultServerOpensOnWelcome() {
        viewModel = withDefaultServer()

        assertEquals(OnboardingUiState.Welcome(), state)
    }

    @Test
    fun signInToDefaultServerSavesItAndCompletes() = runTest {
        viewModel = withDefaultServer()

        viewModel.onAction(OnboardingAction.SignInToDefaultServer)

        assertEquals(OnboardingUiState.Completed, state)
        assertEquals("https://homolog.usesecuro.com/", repository.serverConfig.first()!!.baseUrl)
    }

    @Test
    fun welcomeLocksWhileConnectingToDefaultServer() = runTest {
        viewModel = withDefaultServer()
        val gate = CompletableDeferred<Unit>()
        repository.serverCheckGate = gate

        viewModel.onAction(OnboardingAction.SignInToDefaultServer)
        assertEquals(OnboardingUiState.Welcome(isConnecting = true), state)
        // Neither a second tap nor the own-server link leaves the screen mid-check.
        viewModel.onAction(OnboardingAction.UseOwnServer)
        assertEquals(OnboardingUiState.Welcome(isConnecting = true), state)

        gate.complete(Unit)
        assertEquals(OnboardingUiState.Completed, state)
    }

    @Test
    fun unreachableDefaultServerSaysSoPlainlyAndRetryClearsIt() {
        viewModel = withDefaultServer()
        repository.nextServerCheckResult = ServerCheckResult.Failure(ConnectionError.TIMEOUT)

        viewModel.onAction(OnboardingAction.SignInToDefaultServer)
        assertEquals(OnboardingUiState.Welcome(failure = OnboardingFailure.HostedUnavailable), state)

        viewModel.onAction(OnboardingAction.Retry)
        assertEquals(OnboardingUiState.Welcome(), state)
    }

    @Test
    fun defaultServerAnsweringAsSomethingElseIsAlsoUnavailable() {
        viewModel = withDefaultServer()
        repository.nextServerCheckResult = ServerCheckResult.NotSecuro

        viewModel.onAction(OnboardingAction.SignInToDefaultServer)

        assertEquals(OnboardingUiState.Welcome(failure = OnboardingFailure.HostedUnavailable), state)
    }

    @Test
    fun ownServerOpensAddressStepAndBackReturnsToWelcome() {
        viewModel = withDefaultServer()

        viewModel.onAction(OnboardingAction.UseOwnServer)
        assertEquals(OnboardingUiState.EnterServer(canGoBack = true), state)

        viewModel.onAction(OnboardingAction.BackToWelcome)
        assertEquals(OnboardingUiState.Welcome(), state)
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
